package ma.ensa.stageensa.agreements;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import ma.ensa.stageensa.accounts.Scopes;
import ma.ensa.stageensa.shared.audit.AuditService;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.files.DocumentService;
import ma.ensa.stageensa.shared.notify.NotificationService;
import ma.ensa.stageensa.shared.params.ParameterService;
import ma.ensa.stageensa.shared.params.RuleKey;
import ma.ensa.stageensa.shared.pdf.PdfService;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.time.SchoolTime;
import ma.ensa.stageensa.shared.year.YearService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Module 4 : complément, soumission, validation avec PDF numéroté, signature, annulation et avenants (RG25 à RG31). */
@Service
public class AgreementService {

    private static final DateTimeFormatter FR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final AgreementRepository agreements;
    private final AgreementAmendmentRepository amendments;
    private final AgreementAccess access;
    private final AgreementNumbering numbering;
    private final Scopes scopes;
    private final YearService years;
    private final ParameterService parameters;
    private final DocumentService documents;
    private final PdfService pdf;
    private final NotificationService notifications;
    private final AuditService audit;
    private final SchoolTime time;
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public AgreementService(AgreementRepository agreements, AgreementAmendmentRepository amendments,
                            AgreementAccess access, AgreementNumbering numbering, Scopes scopes, YearService years,
                            ParameterService parameters, DocumentService documents, PdfService pdf,
                            NotificationService notifications, AuditService audit, SchoolTime time, JdbcTemplate jdbc,
                            ObjectMapper mapper) {
        this.agreements = agreements;
        this.amendments = amendments;
        this.access = access;
        this.numbering = numbering;
        this.scopes = scopes;
        this.years = years;
        this.parameters = parameters;
        this.documents = documents;
        this.pdf = pdf;
        this.notifications = notifications;
        this.audit = audit;
        this.time = time;
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    /** Verrouille l'année puis la convention, après contrôle du périmètre. */
    private Agreement locked(Actor actor, long id, AgreementAccess.Relation... allowed) {
        access.require(actor, id, allowed);
        // Lecture JDBC de l'année : l'entité est chargée une seule fois, sous verrou, donc à jour.
        years.lockForMutation(jdbc.queryForObject("SELECT year_id FROM agreement WHERE id = ?", Long.class, id));
        return agreements.lockById(id).orElseThrow(() -> BusinessException.notFound("Convention"));
    }

    /** F4.2, RG25 : tuteur, sujet, missions et gratification par le responsable de l'entreprise. */
    @Transactional
    public void complete(Actor actor, long id, Long tutorId, String subject, String missions, boolean hasStipend,
                         BigDecimal amount) {
        Agreement g = locked(actor, id, AgreementAccess.Relation.MANAGER);
        if (tutorId == null) {
            throw BusinessException.invalidField("tutorId", "Le tuteur est obligatoire.");
        }
        Long tutorCompany = jdbc.query("""
                SELECT m.company_id FROM company_member m JOIN account a ON a.id = m.account_id
                WHERE m.account_id = ? AND a.active = 1""", rs -> rs.next() ? rs.getLong(1) : null, tutorId);
        if (tutorCompany == null || tutorCompany.longValue() != g.getCompanyId()) {
            throw BusinessException.invalidField("tutorId", "Le tuteur doit être un compte actif de votre entreprise.");
        }
        boolean reopened = g.complete(tutorId, subject == null ? null : subject.trim(),
                missions == null ? null : missions.trim(), hasStipend, amount, time.now());
        if (reopened) {
            audit.record(actor, "CONVENTION_REPRISE", "CONVENTION", id, g.getYearId(), g.getProgramId(), null,
                    "Correction après refus : nouveau tour de soumission");
        }
    }

    /** RG26 : soumission à la coordination de la filière. */
    @Transactional
    public void submit(Actor actor, long id) {
        Agreement g = locked(actor, id, AgreementAccess.Relation.MANAGER);
        g.submit(time.now());
        audit.record(actor, "CONVENTION_SOUMISE", "CONVENTION", id, g.getYearId(), g.getProgramId(), null,
                "Tour " + g.getSubmissionRound());
        notifications.notifyAll(notifications.coordinatorsOf(g.getProgramId()),
                "agreement:" + id + ":round:" + g.getSubmissionRound() + ":submitted", "Convention à valider",
                "La convention de " + studentName(g) + " attend votre validation.", "/coordination/conventions/" + id);
    }

    /**
     * F4.3, F4.4, RG27, RG30 : validation avant la date de début, réservation du numéro, instantané et PDF,
     * dans une même transaction (un échec annule le numéro et le document).
     */
    @Transactional
    public void decide(Actor actor, long id, boolean approve, String reason) {
        Agreement g = locked(actor, id, AgreementAccess.Relation.COORDINATOR);
        Instant now = time.now();
        if (!approve) {
            g.refuse(reason, now);
            audit.record(actor, "CONVENTION_REFUSEE", "CONVENTION", id, g.getYearId(), g.getProgramId(), reason, null);
            notifyParties(g, "agreement:" + id + ":round:" + g.getSubmissionRound() + ":refused", "Convention refusée",
                    "La convention est refusée par la coordination. Motif : " + reason.trim());
            return;
        }
        if (g.getStatus() != AgreementStatus.A_VALIDER) {
            throw BusinessException.conflict("INVALID_TRANSITION", "La convention n'est pas en attente de validation.");
        }
        if (!time.today().isBefore(g.getStartDate())) {
            throw BusinessException.conflict("AGREEMENT_TOO_LATE",
                    "La convention doit être validée avant la date de début du stage (" + FR.format(g.getStartDate())
                            + "). Annulez-la ou faites corriger la période.");
        }
        YearService.Year year = years.get(g.getYearId());
        String reference = numbering.next(year.firstYear());
        Map<String, Object> snapshot = snapshot(g, reference, actor, now);
        String json;
        try {
            json = mapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
        byte[] bytes = renderAgreement(snapshot);
        long documentId = documents.storeGenerated("CONVENTION", reference + ".pdf", bytes, null);
        g.validate(reference, json, documentId, actor.id(), now);
        audit.record(actor, "CONVENTION_VALIDEE", "CONVENTION", id, g.getYearId(), g.getProgramId(), null, reference);
        notifyParties(g, "agreement:" + id + ":validated", "Convention validée",
                "La convention " + reference + " est validée. Téléchargez le PDF, faites-le signer puis déposez la "
                        + "version signée.");
    }

    /** F4.5, RG31 : dépôt du PDF signé, subordonné à un tuteur et à un encadrant affecté. */
    @Transactional
    public void sign(Actor actor, long id, MultipartFile signedPdf) {
        Agreement g = locked(actor, id, AgreementAccess.Relation.STUDENT, AgreementAccess.Relation.MANAGER,
                AgreementAccess.Relation.COORDINATOR);
        if (g.getStatus() != AgreementStatus.VALIDEE) {
            throw BusinessException.conflict("INVALID_TRANSITION", "Seule une convention validée peut être signée.");
        }
        if (g.getTutorAccountId() == null) {
            throw BusinessException.conflict("TUTOR_REQUIRED", "Un tuteur doit être désigné avant la signature.");
        }
        Long supervisors = jdbc.queryForObject(
                "SELECT COUNT(*) FROM supervision WHERE agreement_id = ? AND ended_at IS NULL", Long.class, id);
        if (supervisors == null || supervisors != 1) {
            throw BusinessException.conflict("SUPERVISOR_REQUIRED",
                    "La coordination doit affecter un encadrant pédagogique avant le dépôt de la version signée.");
        }
        long documentId = documents.storeUpload("CONVENTION_SIGNEE", signedPdf, actor.id(),
                DocumentService.DEFAULT_MAX_BYTES, "file");
        g.sign(documentId, time.now());
        audit.record(actor, "CONVENTION_SIGNEE", "CONVENTION", id, g.getYearId(), g.getProgramId(), null,
                g.getReference());
        notifyParties(g, "agreement:" + id + ":signed", "Convention signée",
                "La convention " + g.getReference() + " est signée : le suivi du stage est ouvert.");
    }

    /** RG26 : annulation tracée par la coordination avant signature. */
    @Transactional
    public void cancel(Actor actor, long id, String reason) {
        Agreement g = locked(actor, id, AgreementAccess.Relation.COORDINATOR);
        g.cancel(reason, time.now());
        jdbc.update("UPDATE supervision SET ended_at = ? WHERE agreement_id = ? AND ended_at IS NULL",
                ma.ensa.stageensa.shared.Sql.utc(time.now()), id);
        audit.record(actor, "CONVENTION_ANNULEE", "CONVENTION", id, g.getYearId(), g.getProgramId(), reason, null);
        notifyParties(g, "agreement:" + id + ":cancelled", "Convention annulée",
                "La convention est annulée par la coordination. Motif : " + reason.trim());
    }

    public record AmendmentInput(String reason, LocalDate newEndDate, String newSubject, String newMissions,
                                 Long newTutorId, BigDecimal newStipend) {
    }

    /** RG29 : demande d'avenant sur une convention signée. */
    @Transactional
    public long requestAmendment(Actor actor, long id, AmendmentInput in) {
        Agreement g = locked(actor, id, AgreementAccess.Relation.MANAGER, AgreementAccess.Relation.COORDINATOR);
        if (g.getStatus() != AgreementStatus.SIGNEE) {
            throw BusinessException.conflict("INVALID_TRANSITION", "Un avenant ne concerne qu'une convention signée.");
        }
        if (in.reason() == null || in.reason().isBlank()) {
            throw BusinessException.invalidField("reason", "Le motif de l'avenant est obligatoire.");
        }
        if (in.newEndDate() == null && blank(in.newSubject()) && blank(in.newMissions()) && in.newTutorId() == null
                && in.newStipend() == null) {
            throw BusinessException.badRequest("AMENDMENT_EMPTY", "Indiquez au moins une modification.");
        }
        if (in.newEndDate() != null && !in.newEndDate().isAfter(g.getStartDate())) {
            throw BusinessException.invalidField("newEndDate", "La nouvelle fin doit suivre la date de début.");
        }
        if (in.newStipend() != null && in.newStipend().signum() <= 0) {
            throw BusinessException.invalidField("newStipend", "Le montant doit être strictement positif.");
        }
        if (in.newTutorId() != null) {
            Long company = jdbc.query("SELECT company_id FROM company_member WHERE account_id = ?",
                    rs -> rs.next() ? rs.getLong(1) : null, in.newTutorId());
            if (company == null || company.longValue() != g.getCompanyId()) {
                throw BusinessException.invalidField("newTutorId", "Le tuteur doit appartenir à l'entreprise.");
            }
        }
        if (jdbc.queryForObject("SELECT COUNT(*) FROM agreement_amendment WHERE agreement_id = ? AND status = 'DEMANDE'",
                Long.class, id) > 0) {
            throw BusinessException.conflict("AMENDMENT_PENDING", "Un avenant est déjà en attente de décision.");
        }
        Integer version = jdbc.queryForObject(
                "SELECT COALESCE(MAX(version_no), 0) + 1 FROM agreement_amendment WHERE agreement_id = ?", Integer.class, id);
        AgreementAmendment a = amendments.save(new AgreementAmendment(id, version, in.reason().trim(), in.newEndDate(),
                blank(in.newSubject()) ? null : in.newSubject().trim(), blank(in.newMissions()) ? null : in.newMissions().trim(),
                in.newTutorId(), in.newStipend(), actor.id(), time.now()));
        audit.record(actor, "AVENANT_DEMANDE", "CONVENTION", id, g.getYearId(), g.getProgramId(), in.reason(),
                "Avenant n° " + version);
        notifications.notifyAll(notifications.coordinatorsOf(g.getProgramId()), "amendment:" + a.getId() + ":requested",
                "Avenant à examiner", "Avenant n° " + version + " demandé pour " + g.getReference() + ".",
                "/coordination/conventions/" + id);
        return a.getId();
    }

    @Transactional
    public void decideAmendment(Actor actor, long agreementId, long amendmentId, boolean approve, String reason) {
        Agreement g = locked(actor, agreementId, AgreementAccess.Relation.COORDINATOR);
        AgreementAmendment a = amendments.findById(amendmentId)
                .filter(x -> x.getAgreementId() == agreementId)
                .orElseThrow(() -> BusinessException.notFound("Avenant"));
        if (approve && a.getNewEndDate() != null && !a.getNewEndDate().equals(g.getEndDate())) {
            requireEndDateStillValid(g, a.getNewEndDate());
        }
        a.decide(approve, reason, actor.id(), time.now());
        if (approve) {
            g.applyAmendment(a.getNewEndDate(), a.getNewSubject(), a.getNewMissions(), a.getNewTutorId(),
                    a.getNewStipend(), time.now());
        }
        audit.record(actor, approve ? "AVENANT_APPROUVE" : "AVENANT_REFUSE", "CONVENTION", agreementId, g.getYearId(),
                g.getProgramId(), reason, "Avenant n° " + a.getVersionNo());
        notifyParties(g, "amendment:" + amendmentId + ":decided", approve ? "Avenant approuvé" : "Avenant refusé",
                "L'avenant n° " + a.getVersionNo() + " de " + g.getReference() + " est "
                        + (approve ? "approuvé." : "refusé. Motif : " + reason));
    }

    /**
     * D08 : RG36 et RG38 revérifiés à l'approbation, même si la demande était valide quand elle a été faite.
     * La soutenance est verrouillée après la convention, dans l'ordre commun aux soutenances ; un refus
     * annule la transaction et laisse l'avenant en attente.
     */
    private void requireEndDateStillValid(Agreement g, LocalDate newEnd) {
        Map<String, Object> defense = jdbc.query("SELECT status, starts_at FROM defense WHERE agreement_id = ? FOR UPDATE",
                rs -> rs.next() ? Map.of("status", rs.getString(1),
                        "start", rs.getTimestamp(2) == null ? "" : rs.getTimestamp(2).toInstant()) : null, g.getId());
        if (defense != null && "PV_VALIDE".equals(defense.get("status"))) {
            throw BusinessException.conflict("MINUTES_LOCKED",
                    "Le procès-verbal de la soutenance est validé : la période du stage ne peut plus changer (RG43).");
        }
        if (defense != null && defense.get("start") instanceof Instant start && !time.dateOf(start).isAfter(newEnd)) {
            throw BusinessException.conflict("DEFENSE_BEFORE_END",
                    "La soutenance est planifiée le " + FR.format(time.dateOf(start)) + ", avant ou le jour de la nouvelle fin ("
                            + FR.format(newEnd) + ", RG38). Replanifiez d'abord la soutenance après le " + FR.format(newEnd)
                            + ", puis approuvez l'avenant.");
        }
        Timestamp evaluated = jdbc.query("SELECT submitted_at FROM tutor_evaluation WHERE agreement_id = ?",
                rs -> rs.next() ? rs.getTimestamp(1) : null, g.getId());
        if (evaluated != null && !time.dateOf(evaluated.toInstant()).isAfter(newEnd)) {
            throw BusinessException.conflict("EVALUATION_BEFORE_END",
                    "L'évaluation du tuteur a été saisie le " + FR.format(time.dateOf(evaluated.toInstant()))
                            + ", avant la nouvelle fin (" + FR.format(newEnd) + ", RG36) : l'avenant ne peut pas être approuvé.");
        }
    }

    /** RG28 : alerte au coordinateur pour une convention non signée à J−N du début (tâche planifiée, idempotente). */
    @Transactional
    public int signatureAlerts() {
        LocalDate today = time.today();
        int sent = 0;
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT g.id, g.program_id, g.start_date, g.year_id, g.status FROM agreement g
                JOIN academic_year y ON y.id = g.year_id AND y.status = 'ACTIVE'
                WHERE g.status IN ('BROUILLON','A_VALIDER','VALIDEE','REFUSEE') AND g.start_date >= ?""", today);
        for (Map<String, Object> r : rows) {
            long yearId = ((Number) r.get("year_id")).longValue();
            int days = parameters.rules(yearId).get(RuleKey.SIGNATURE_ALERT_DAYS);
            LocalDate start = ((java.sql.Date) r.get("start_date")).toLocalDate();
            if (start.minusDays(days).isAfter(today)) {
                continue;
            }
            long id = ((Number) r.get("id")).longValue();
            // Revérification sous verrou partagé : une signature, une annulation ou un archivage survenu pendant la
            // tâche supprime l'alerte (RG28, RG48).
            Map<String, Object> fresh = jdbc.queryForMap("""
                    SELECT g.status, y.status AS year_status FROM agreement g JOIN academic_year y ON y.id = g.year_id
                    WHERE g.id = ? FOR SHARE""", id);
            if (!"ACTIVE".equals(fresh.get("year_status"))
                    || !List.of("BROUILLON", "A_VALIDER", "VALIDEE", "REFUSEE").contains((String) fresh.get("status"))) {
                continue;
            }
            Agreement g = agreements.findById(id).orElseThrow();
            for (Long coordinator : notifications.coordinatorsOf(((Number) r.get("program_id")).longValue())) {
                if (notifications.notify(coordinator, "agreement:" + id + ":signature-alert", "Convention non signée",
                        "La convention de " + studentName(g) + " (état " + r.get("status") + ") n'est pas signée et "
                                + "le stage commence le " + FR.format(start) + ".", "/coordination/conventions/" + id)) {
                    sent++;
                }
            }
        }
        return sent;
    }

    private Map<String, Object> snapshot(Agreement g, String reference, Actor coordinator, Instant at) {
        Map<String, Object> s = new LinkedHashMap<>();
        jdbc.query("""
                SELECT a.full_name, a.email, st.student_number, p.code, p.label, e.level, y.label AS year_label,
                       c.name AS company, c.sector, c.city, mgr.full_name AS manager, t.full_name AS tutor,
                       t.email AS tutor_email, tm.job_title AS tutor_title, o.title AS offer_title, o.location
                FROM agreement g
                JOIN account a ON a.id = g.student_id JOIN student st ON st.account_id = g.student_id
                JOIN application ap ON ap.id = g.application_id JOIN enrollment e ON e.id = ap.enrollment_id
                JOIN program p ON p.id = g.program_id JOIN academic_year y ON y.id = g.year_id
                JOIN company c ON c.id = g.company_id JOIN offer o ON o.id = ap.offer_id
                LEFT JOIN company_member mm ON mm.company_id = c.id AND mm.is_manager = 1
                LEFT JOIN account mgr ON mgr.id = mm.account_id
                LEFT JOIN account t ON t.id = g.tutor_account_id LEFT JOIN company_member tm ON tm.account_id = t.id
                WHERE g.id = ? LIMIT 1""", rs -> {
            s.put("reference", reference);
            s.put("anneeUniversitaire", rs.getString("year_label"));
            s.put("etudiant", rs.getString("full_name"));
            s.put("numeroEtudiant", rs.getString("student_number"));
            s.put("emailEtudiant", rs.getString("email"));
            s.put("filiere", rs.getString("code") + " — " + rs.getString("label"));
            s.put("niveau", rs.getInt("level"));
            s.put("entreprise", rs.getString("company"));
            s.put("secteur", rs.getString("sector"));
            s.put("ville", rs.getString("city"));
            s.put("lieu", rs.getString("location"));
            s.put("responsable", rs.getString("manager"));
            s.put("tuteur", rs.getString("tutor"));
            s.put("fonctionTuteur", rs.getString("tutor_title"));
            s.put("emailTuteur", rs.getString("tutor_email"));
            s.put("offre", rs.getString("offer_title"));
        }, g.getId());
        s.put("type", g.getOfferType());
        s.put("debut", g.getStartDate().toString());
        s.put("fin", g.getEndDate().toString());
        s.put("sujet", g.getSubject());
        s.put("missions", g.getMissions());
        s.put("gratificationMensuelle", g.isHasStipend() ? g.getMonthlyStipend().toPlainString() : null);
        s.put("validePar", coordinator.name());
        s.put("valideLe", at.toString());
        return s;
    }

    /** Met en page l'instantané validé : parties, articles, lieu et date, signatures (aucune donnée ajoutée). */
    private byte[] renderAgreement(Map<String, Object> s) {
        String filiere = str(s.get("filiere"));
        String code = filiere.contains(" — ") ? filiere.substring(0, filiere.indexOf(" — ")) : filiere;
        LocalDate start = LocalDate.parse(str(s.get("debut")));
        LocalDate end = LocalDate.parse(str(s.get("fin")));
        LocalDate validated = Instant.parse(str(s.get("valideLe"))).atZone(time.zone()).toLocalDate();
        String type = label(str(s.get("type")));

        Map<String, String> school = new LinkedHashMap<>();
        school.put("Établissement", "École Nationale des Sciences Appliquées de Khouribga");
        school.put("Filière", filiere);
        school.put("Convention validée par", s.get("validePar") + ", coordination de la filière " + code + ", le "
                + longDate(validated));
        Map<String, String> company = new LinkedHashMap<>();
        company.put("Raison sociale", str(s.get("entreprise")));
        company.put("Secteur d'activité", str(s.get("secteur")));
        company.put("Ville", str(s.get("ville")));
        company.put("Représenté par", str(s.get("responsable")));
        Map<String, String> student = new LinkedHashMap<>();
        student.put("Nom et prénom", str(s.get("etudiant")));
        student.put("Numéro d'étudiant", str(s.get("numeroEtudiant")));
        student.put("Niveau", s.get("niveau") + "e année");
        student.put("Courriel", str(s.get("emailEtudiant")));

        String tutor = str(s.get("tuteur")) + (s.get("fonctionTuteur") == null ? "" : ", " + s.get("fonctionTuteur"))
                + (s.get("emailTuteur") == null ? "" : " (" + s.get("emailTuteur") + ")");
        String stipend = s.get("gratificationMensuelle") == null
                ? "Le stage n'est pas assorti d'une gratification."
                : "Le stagiaire perçoit une gratification mensuelle de "
                        + money(new BigDecimal(str(s.get("gratificationMensuelle")))) + " MAD.";
        List<String> missions = missions(str(s.get("missions")));

        List<PdfService.Article> articles = List.of(
                new PdfService.Article("Objet", "La présente convention encadre le stage (" + type.toLowerCase(java.util.Locale.FRENCH)
                        + ") effectué par le stagiaire au sein de l'organisme d'accueil, sur le sujet : « "
                        + str(s.get("sujet")) + " »."),
                new PdfService.Article("Période et lieu", "Le stage se déroule du " + longDate(start) + " au "
                        + longDate(end) + ", à l'adresse suivante : " + s.get("lieu") + ", " + s.get("ville") + "."),
                new PdfService.Article("Missions confiées", missions.size() == 1 ? missions.get(0) : null,
                        missions.size() == 1 ? List.of() : missions),
                new PdfService.Article("Encadrement", "Le suivi dans l'organisme d'accueil est assuré par le tuteur : "
                        + tutor + ". Le suivi pédagogique est assuré par un enseignant encadrant désigné par la "
                        + "coordination de la filière."),
                new PdfService.Article("Gratification", stipend),
                new PdfService.Article("Statut du stagiaire",
                        "Le stagiaire reste inscrit à l'ENSA Khouribga pendant toute la durée du stage."),
                new PdfService.Article("Modification de la convention",
                        "Toute modification de la présente convention après signature fait l'objet d'un avenant."));

        Map<String, String> keyFacts = new LinkedHashMap<>();
        keyFacts.put("Début du stage", longDate(start));
        keyFacts.put("Fin du stage", longDate(end));
        keyFacts.put("Ville", str(s.get("ville")));

        return pdf.convention(new PdfService.Convention(str(s.get("reference")), type,
                "Année universitaire " + s.get("anneeUniversitaire"), str(s.get("sujet")), keyFacts,
                List.of(new PdfService.Party("L'établissement d'enseignement", school),
                        new PdfService.Party("L'organisme d'accueil", company),
                        new PdfService.Party("Le stagiaire", student)),
                articles,
                "Fait à Khouribga, le " + longDate(validated) + ".",
                List.of(new PdfService.Signature("Le stagiaire", str(s.get("etudiant")),
                                "Mention « Lu et approuvé », date et signature"),
                        new PdfService.Signature("L'organisme d'accueil", str(s.get("responsable")),
                                "Date, signature et cachet"),
                        new PdfService.Signature("L'établissement", "Pour l'ENSA Khouribga",
                                "Date, signature et cachet"))));
    }

    private static String longDate(LocalDate d) {
        return PdfService.longDate(d);
    }

    private static String money(BigDecimal amount) {
        return PdfService.decimal(amount);
    }

    /** Une mission par ligne ; la numérotation saisie (« 1. », « - ») est retirée, le PDF renumérote. */
    static List<String> missions(String text) {
        List<String> items = text.lines().map(String::strip).filter(l -> !l.isEmpty())
                .map(l -> l.replaceFirst("^(\\d+[.)]|[-•*])\\s*", "")).toList();
        return items.isEmpty() ? List.of("—") : items;
    }

    static String label(String type) {
        return switch (type) {
            case "STAGE_INITIATION" -> "Stage d'initiation";
            case "STAGE_ETE" -> "Stage d'été";
            case "PFE" -> "Projet de fin d'études";
            default -> type;
        };
    }

    private void notifyParties(Agreement g, String key, String title, String body) {
        Set<Long> recipients = new java.util.LinkedHashSet<>();
        recipients.add(g.getStudentId());
        recipients.addAll(jdbc.queryForList("""
                SELECT m.account_id FROM company_member m JOIN account a ON a.id = m.account_id
                WHERE m.company_id = ? AND m.is_manager = 1 AND a.active = 1""", Long.class, g.getCompanyId()));
        if (g.getTutorAccountId() != null) {
            recipients.add(g.getTutorAccountId());
        }
        recipients.addAll(jdbc.queryForList("SELECT teacher_id FROM supervision WHERE agreement_id = ? AND ended_at IS NULL",
                Long.class, g.getId()));
        notifications.notifyAll(recipients, key, title, body, "/dossiers/" + g.getId());
    }

    private String studentName(Agreement g) {
        return jdbc.queryForObject("SELECT full_name FROM account WHERE id = ?", String.class, g.getStudentId());
    }

    private static String str(Object o) {
        return o == null ? "—" : o.toString();
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    public Scopes scopes() {
        return scopes;
    }
}
