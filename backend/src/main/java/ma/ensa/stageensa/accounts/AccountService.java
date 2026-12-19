package ma.ensa.stageensa.accounts;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import ma.ensa.stageensa.shared.audit.AuditService;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.files.DocumentService;
import ma.ensa.stageensa.shared.notify.NotificationService;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.security.EmailNormalizer;
import ma.ensa.stageensa.shared.security.Role;
import ma.ensa.stageensa.shared.time.SchoolTime;
import ma.ensa.stageensa.shared.year.YearService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Cas d'usage du module 1 : inscriptions, comptes enseignants, validation entreprise, activation, profils. */
@Service
public class AccountService {

    private final AccountRepository accounts;
    private final StudentRepository students;
    private final TeacherRepository teachers;
    private final CompanyRepository companies;
    private final CompanyMemberRepository members;
    private final ProgramRepository programs;
    private final EnrollmentRepository enrollments;
    private final PasswordEncoder encoder;
    private final YearService years;
    private final AuditService audit;
    private final NotificationService notifications;
    private final DocumentService documents;
    private final Scopes scopes;
    private final SchoolTime time;
    private final JdbcTemplate jdbc;
    private final PasswordService passwords;
    private final PasswordPolicy policy;
    private final TokenService tokens;

    public AccountService(AccountRepository accounts, StudentRepository students, TeacherRepository teachers,
                          CompanyRepository companies, CompanyMemberRepository members, ProgramRepository programs,
                          EnrollmentRepository enrollments, PasswordEncoder encoder, YearService years,
                          AuditService audit, NotificationService notifications, DocumentService documents,
                          Scopes scopes, SchoolTime time, JdbcTemplate jdbc, PasswordService passwords,
                          PasswordPolicy policy, TokenService tokens) {
        this.accounts = accounts;
        this.students = students;
        this.teachers = teachers;
        this.companies = companies;
        this.members = members;
        this.programs = programs;
        this.enrollments = enrollments;
        this.encoder = encoder;
        this.years = years;
        this.audit = audit;
        this.notifications = notifications;
        this.documents = documents;
        this.scopes = scopes;
        this.time = time;
        this.jdbc = jdbc;
        this.passwords = passwords;
        this.policy = policy;
        this.tokens = tokens;
    }

    private Account newAccount(String email, String password, Role role, String name) {
        if (accounts.existsByEmailNormalized(EmailNormalizer.normalize(email))) {
            throw new BusinessException(org.springframework.http.HttpStatus.CONFLICT, "EMAIL_TAKEN",
                    "Cette adresse e-mail est déjà associée à un compte.",
                    java.util.List.of(new BusinessException.FieldError("email", "Adresse déjà utilisée.")),
                    java.util.Map.of());
        }
        try {
            return accounts.saveAndFlush(new Account(email, encoder.encode(password), role, name, time.now()));
        } catch (DataIntegrityViolationException e) {
            throw BusinessException.conflict("EMAIL_TAKEN", "Cette adresse e-mail est déjà associée à un compte.");
        }
    }

    /** F1.1, RG1, RG4 : inscription de l'étudiant pour l'année courante. */
    @Transactional
    public long registerStudent(AccountDtos.StudentRegistration r) {
        YearService.Year year = years.current();
        years.lockForMutation(year.id());
        Program program = programs.findByCode(r.programCode())
                .orElseThrow(() -> BusinessException.invalidField("programCode", "Filière inconnue."));
        if (r.level() < 1 || r.level() > program.getYearsCount()) {
            throw BusinessException.invalidField("level",
                    "Année d'étude attendue entre 1 et " + program.getYearsCount() + ".");
        }
        String number = r.studentNumber().trim().toUpperCase();
        if (students.existsByStudentNumber(number)) {
            throw new BusinessException(org.springframework.http.HttpStatus.CONFLICT, "STUDENT_NUMBER_TAKEN",
                    "Ce numéro d'étudiant est déjà inscrit.",
                    java.util.List.of(new BusinessException.FieldError("studentNumber", "Numéro déjà utilisé.")),
                    java.util.Map.of());
        }
        policy.validate(r.password(), r.email(), r.fullName());
        Account account = newAccount(r.email(), r.password(), Role.ETUDIANT, r.fullName());
        try {
            students.saveAndFlush(new Student(account.getId(), number));
        } catch (DataIntegrityViolationException e) {
            throw BusinessException.conflict("STUDENT_NUMBER_TAKEN", "Ce numéro d'étudiant est déjà inscrit.");
        }
        enrollments.save(new Enrollment(account.getId(), year.id(), program, r.level()));
        audit.record(new Actor(account.getId(), Role.ETUDIANT, account.getFullName(), account.getEmail()),
                "INSCRIPTION_ETUDIANT", "COMPTE", account.getId(), year.id(), program.getId(), null, number);
        return account.getId();
    }

    /** F1.2, RG3 : l'entreprise s'inscrit, se connecte, mais reste en attente de validation. */
    @Transactional
    public long registerCompany(AccountDtos.CompanyRegistration r) {
        Company company = companies.save(new Company(r.companyName(), r.sector(), r.city(), time.now()));
        policy.validate(r.password(), r.email(), r.managerName());
        Account account = newAccount(r.email(), r.password(), Role.ENTREPRISE, r.managerName());
        members.save(new CompanyMember(account.getId(), company.getId(), true, r.jobTitle()));
        audit.record(new Actor(account.getId(), Role.ENTREPRISE, account.getFullName(), account.getEmail()),
                "INSCRIPTION_ENTREPRISE", "ENTREPRISE", company.getId(), null, null, null, company.getName());
        for (Long coordinator : jdbc.queryForList(
                "SELECT DISTINCT cp.account_id FROM coordinator_program cp JOIN account a ON a.id = cp.account_id "
                        + "WHERE a.active = 1", Long.class)) {
            notifications.notify(coordinator, "company:" + company.getId() + ":registered",
                    "Entreprise à valider", company.getName() + " (" + company.getCity() + ") attend la validation "
                            + "de son compte.", "/coordination/validations");
        }
        return account.getId();
    }

    /** F1.3 : création d'un compte enseignant par le coordinateur. */
    @Transactional
    public long createTeacher(Actor actor, AccountDtos.TeacherCreation r) {
        actor.require(Role.COORDINATEUR);
        Account account = newAccount(r.email(), TokenService.secret(), Role.ENSEIGNANT, r.fullName());
        teachers.save(new Teacher(account.getId(), r.department()));
        passwords.invite(actor, account.getId());
        audit.record(actor, "CREATION_ENSEIGNANT", "COMPTE", account.getId(), null, null, null, account.getEmail());
        return account.getId();
    }

    /** F1.6 : validation ou refus motivé d'une entreprise (RG45). */
    @Transactional
    public void decideCompany(Actor actor, long companyId, boolean approve, String reason) {
        actor.require(Role.COORDINATEUR);
        Company company = companies.findById(companyId).orElseThrow(() -> BusinessException.notFound("Entreprise"));
        company.decide(approve, reason, actor.id(), time.now());
        audit.record(actor, approve ? "ENTREPRISE_VALIDEE" : "ENTREPRISE_REFUSEE", "ENTREPRISE", companyId, null,
                null, approve ? null : reason, company.getName());
        for (CompanyMember m : members.findByCompanyId(companyId)) {
            if (m.isManager()) {
                notifications.notify(m.getAccountId(), "company:" + companyId + ":decision:" + time.now().toEpochMilli(),
                        approve ? "Compte entreprise validé" : "Compte entreprise refusé",
                        approve ? "Votre entreprise est validée : vous pouvez soumettre vos offres."
                                : "La coordination a refusé votre compte. Motif : " + reason, "/entreprise/offres");
            }
        }
    }

    /** F1.7, RG5 : activation et désactivation, avec révocation des sessions par ActiveAccountFilter. */
    @Transactional
    public void setActive(Actor actor, long accountId, boolean active, String reason) {
        actor.require(Role.COORDINATEUR);
        if (accountId == actor.id()) {
            throw BusinessException.conflict("SELF_DEACTIVATION", "Vous ne pouvez pas modifier votre propre compte.");
        }
        Account account = accounts.lockById(accountId).orElseThrow(() -> BusinessException.notFound("Compte"));
        requireManageable(actor, account);
        if (active) {
            account.activate();
        } else {
            account.deactivate(time.now());
            tokens.revoke(accountId, null);
            jdbc.update("UPDATE account SET credentials_version = credentials_version + 1 WHERE id = ?", accountId);
        }
        audit.record(actor, active ? "COMPTE_ACTIVE" : "COMPTE_DESACTIVE", "COMPTE", accountId, null,
                programOfStudent(account), reason, account.getEmail());
    }

    /** RG5 : suppression seulement sans candidature ni convention ; sinon désactivation. */
    @Transactional
    public void delete(Actor actor, long accountId) {
        actor.require(Role.COORDINATEUR);
        Account account = accounts.lockById(accountId).orElseThrow(() -> BusinessException.notFound("Compte"));
        requireManageable(actor, account);
        Long linked = jdbc.queryForObject("""
                SELECT (SELECT COUNT(*) FROM application WHERE student_id = ?)
                     + (SELECT COUNT(*) FROM agreement WHERE student_id = ? OR tutor_account_id = ?)
                     + (SELECT COUNT(*) FROM supervision WHERE teacher_id = ?)
                     + (SELECT COUNT(*) FROM jury_member WHERE teacher_id = ?)
                     + (SELECT COUNT(*) FROM offer WHERE created_by = ?)
                     + (SELECT COUNT(*) FROM audit_event WHERE actor_id = ?
                          AND action NOT IN ('INSCRIPTION_ETUDIANT', 'INSCRIPTION_ENTREPRISE'))""", Long.class,
                accountId, accountId, accountId, accountId, accountId, accountId, accountId);
        if (linked != null && linked > 0) {
            throw BusinessException.conflict("ACCOUNT_IN_USE",
                    "Ce compte est lié à des candidatures, conventions ou décisions : il peut seulement être désactivé.");
        }
        // RG48 et RG47 : une inscription d'une année archivée fait partie des effectifs figés.
        // Ordre de verrouillage : compte (ci-dessus), puis années par identifiant croissant en partage ;
        // l'archivage prend la même ligne d'année en exclusif, donc l'un attend toujours l'autre.
        List<String> statuses = jdbc.queryForList("""
                SELECT y.status FROM academic_year y
                WHERE y.id IN (SELECT e.year_id FROM enrollment e WHERE e.student_id = ?)
                ORDER BY y.id FOR SHARE""", String.class, accountId);
        if (statuses.contains("ARCHIVED")) {
            throw BusinessException.conflict("ACCOUNT_ARCHIVED",
                    "Ce compte figure dans les effectifs d'une année archivée, consultables en lecture seule : "
                            + "il peut seulement être désactivé.");
        }
        jdbc.update("""
                DELETE m FROM mail_outbox m JOIN account_token t ON t.id = m.account_token_id
                WHERE t.account_id = ?""", accountId);
        jdbc.update("DELETE o FROM mail_outbox o JOIN notification n ON n.id = o.notification_id WHERE n.recipient_id = ?",
                accountId);
        jdbc.update("DELETE FROM notification WHERE recipient_id = ?", accountId);
        // L'événement d'inscription reste au journal ; le libellé conserve le nom de l'auteur supprimé.
        jdbc.update("UPDATE audit_event SET actor_id = NULL WHERE actor_id = ?", accountId);
        jdbc.update("DELETE FROM enrollment WHERE student_id = ?", accountId);
        jdbc.update("UPDATE document SET owner_account_id = NULL WHERE owner_account_id = ?", accountId);
        jdbc.update("DELETE FROM student WHERE account_id = ?", accountId);
        jdbc.update("DELETE FROM teacher WHERE account_id = ?", accountId);
        jdbc.update("DELETE FROM company_member WHERE account_id = ?", accountId);
        accounts.delete(account);
        audit.record(actor, "COMPTE_SUPPRIME", "COMPTE", accountId, null, null, null, account.getEmail());
    }

    private void requireManageable(Actor actor, Account account) {
        if (account.getRole() == Role.COORDINATEUR) {
            throw BusinessException.forbidden("Les comptes coordinateurs ne sont pas gérés depuis cet écran.");
        }
        if (account.getRole() == Role.ETUDIANT) {
            Long program = programOfStudent(account);
            if (program == null || !scopes.coordinatorPrograms(actor.id()).contains(program)) {
                throw BusinessException.notFound("Compte");
            }
        }
    }

    private Long programOfStudent(Account account) {
        if (account.getRole() != Role.ETUDIANT) {
            return null;
        }
        return jdbc.query("SELECT program_id FROM enrollment WHERE student_id = ? ORDER BY year_id DESC LIMIT 1",
                rs -> rs.next() ? rs.getLong(1) : null, account.getId());
    }

    /** F1.5 : profil étudiant (compétences, liens). */
    @Transactional
    public void updateStudentProfile(Actor actor, AccountDtos.StudentProfileUpdate r) {
        actor.require(Role.ETUDIANT);
        Student student = students.findById(actor.id()).orElseThrow(() -> BusinessException.notFound("Profil"));
        Account account = accounts.lockById(actor.id()).filter(Account::isActive)
                .orElseThrow(() -> BusinessException.notFound("Profil"));
        if (r.fullName() != null && !r.fullName().isBlank()) {
            account.rename(r.fullName());
        }
        student.updateProfile(blankToNull(r.phone()), blankToNull(r.skills()), blankToNull(r.links()));
    }

    /** F1.5 : dépôt du CV au format PDF. */
    @Transactional
    public long uploadCv(Actor actor, MultipartFile file) {
        actor.require(Role.ETUDIANT);
        Student student = students.findById(actor.id()).orElseThrow(() -> BusinessException.notFound("Profil"));
        long documentId = documents.storeUpload("CV", file, actor.id(), DocumentService.DEFAULT_MAX_BYTES, "file");
        student.attachCv(documentId);
        return documentId;
    }

    /** Le responsable ajoute un tuteur de son entreprise. */
    @Transactional
    public long addTutor(Actor actor, AccountDtos.TutorCreation r) {
        Scopes.Membership m = scopes.requireManager(actor);
        Account account = newAccount(r.email(), TokenService.secret(), Role.ENTREPRISE, r.fullName());
        members.save(new CompanyMember(account.getId(), m.companyId(), false, r.jobTitle()));
        passwords.invite(actor, account.getId());
        audit.record(actor, "CREATION_TUTEUR", "COMPTE", account.getId(), null, null, null, account.getEmail());
        return account.getId();
    }

    /** Démarrage : crée le premier coordinateur (toutes filières) si aucun n'existe. */
    @Transactional
    public boolean bootstrapCoordinator(String email, String password, String name) {
        Long existing = jdbc.queryForObject("SELECT COUNT(*) FROM account WHERE role = 'COORDINATEUR'", Long.class);
        if (existing != null && existing > 0) {
            return false;
        }
        Account account = newAccount(email, password, Role.COORDINATEUR, name);
        for (Program p : programs.findAll()) {
            jdbc.update("INSERT INTO coordinator_program (account_id, program_id) VALUES (?, ?)", account.getId(), p.getId());
        }
        return true;
    }

    public Set<Long> programsOf(long coordinatorId) {
        return scopes.coordinatorPrograms(coordinatorId);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    Instant now() {
        return time.now();
    }
}
