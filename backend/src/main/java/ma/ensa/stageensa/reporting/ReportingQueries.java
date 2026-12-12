package ma.ensa.stageensa.reporting;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import ma.ensa.stageensa.accounts.AccountQueries;
import ma.ensa.stageensa.accounts.Scopes;
import ma.ensa.stageensa.applications.ApplicationStatus;
import ma.ensa.stageensa.defenses.DefenseService;
import ma.ensa.stageensa.defenses.GradeCalculator;
import ma.ensa.stageensa.offers.OfferQueries;
import ma.ensa.stageensa.shared.Sql;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.params.ParameterService;
import ma.ensa.stageensa.shared.params.RuleKey;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.security.Role;
import ma.ensa.stageensa.shared.time.SchoolTime;
import ma.ensa.stageensa.shared.year.YearService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Module 7 : tableaux de bord (F7.2, F7.3, RG47) et exports (F7.4), restreints au périmètre (RG6). */
@Service
public class ReportingQueries {

    private static final java.time.format.DateTimeFormatter LOCAL =
            java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final OfferQueries offerQueries;
    private final DefenseService defenses;
    private final JdbcTemplate jdbc;
    private final Scopes scopes;
    private final YearService years;
    private final ParameterService parameters;
    private final AccountQueries accounts;
    private final SchoolTime time;

    public ReportingQueries(JdbcTemplate jdbc, Scopes scopes, YearService years, ParameterService parameters,
                            AccountQueries accounts, SchoolTime time, OfferQueries offerQueries,
                            DefenseService defenses) {
        this.offerQueries = offerQueries;
        this.defenses = defenses;
        this.jdbc = jdbc;
        this.scopes = scopes;
        this.years = years;
        this.parameters = parameters;
        this.accounts = accounts;
        this.time = time;
    }

    // ------------------------------------------------------------ étudiant

    public record Deadline(String kind, String label, Instant at, LocalDate date, String link) {
    }

    /** Proposition acceptée par l'entreprise, à confirmer avant son échéance réelle (RG22). */
    public record Proposal(long applicationId, long offerId, String offerTitle, String companyName, String city,
                           LocalDate startDate, LocalDate endDate, Instant expiresAt) {
    }

    /**
     * {@code activeApplications} suit RG17 (SOUMISE, EN_EXAMEN, ENTRETIEN) sur l'année courante, comme le contrôle du
     * service ; les propositions non expirées sont listées à part avec le délai de confirmation paramétré.
     */
    public record StudentDashboard(String yearLabel, Map<String, Long> applicationsByStatus, long activeApplications,
                                   int maxActiveApplications, List<Proposal> proposals, int confirmationDays,
                                   Long agreementId, String agreementStatus,
                                   String agreementReference, String companyName, LocalDate startDate, LocalDate endDate,
                                   String supervisorName, String tutorName, int reportsCount, boolean finalReport,
                                   Long defenseId, String defenseStatus, Instant defenseAt, BigDecimal finalGrade,
                                   String mention, List<Deadline> deadlines, Boolean admitted,
                                   List<InternshipSummary> internships) {
    }

    /**
     * D05 : un stage de l'année, identifié par sa convention. {@code resultBasis} vaut JURY_ET_TUTEUR (PFE, PV)
     * ou TUTEUR (autres types, RG37 et RG41) ; résultat absent tant que la donnée source manque.
     */
    public record InternshipSummary(long agreementId, String offerType, String status, String reference,
                                    String companyName, LocalDate startDate, LocalDate endDate, String supervisorName,
                                    String tutorName, int reportsCount, boolean finalReport, Long defenseId,
                                    String defenseStatus, Instant defenseAt, BigDecimal finalGrade, String mention,
                                    Boolean admitted, String resultBasis, List<Deadline> deadlines) {
    }

    /** F7.2 : candidatures en cours, état de la convention et prochaines échéances. */
    public StudentDashboard student(Actor actor) {
        actor.require(Role.ETUDIANT);
        var year = years.current();
        var rules = parameters.rules(year.id());
        Map<String, Long> byStatus = new LinkedHashMap<>();
        jdbc.query("SELECT status, COUNT(*) FROM application WHERE student_id = ? AND year_id = ? GROUP BY status "
                + "ORDER BY status", rs -> {
            byStatus.put(rs.getString(1), rs.getLong(2));
        }, actor.id(), year.id());
        long active = byStatus.entrySet().stream()
                .filter(e -> ApplicationStatus.ACTIVE.stream().anyMatch(s -> s.name().equals(e.getKey())))
                .mapToLong(Map.Entry::getValue).sum();
        List<Deadline> deadlines = new ArrayList<>();
        Instant now = time.now();
        // RG22 : une acceptation dont l'échéance est passée n'est plus proposée, même avant le passage du job.
        List<Proposal> proposals = jdbc.query("""
                SELECT a.id, o.id AS offer_id, o.title, c.name, o.city, o.start_date, o.end_date, a.expires_at
                FROM application a JOIN offer o ON o.id = a.offer_id JOIN company c ON c.id = o.company_id
                WHERE a.student_id = ? AND a.year_id = ? AND a.status = 'ACCEPTEE' AND a.expires_at > ?
                ORDER BY a.expires_at, a.id""", (rs, i) -> new Proposal(rs.getLong("id"), rs.getLong("offer_id"),
                rs.getString("title"), rs.getString("name"), rs.getString("city"), Sql.date(rs, "start_date"),
                Sql.date(rs, "end_date"), Sql.instant(rs, "expires_at")), actor.id(), year.id(), Sql.utc(now));
        for (Proposal p : proposals) {
            deadlines.add(new Deadline("CONFIRMATION", "Confirmer « " + p.offerTitle() + " »", p.expiresAt(), null,
                    "/etudiant/candidatures"));
        }
        jdbc.query("""
                SELECT i.scheduled_at, o.title FROM interview i JOIN application a ON a.id = i.application_id
                JOIN offer o ON o.id = a.offer_id
                WHERE a.student_id = ? AND a.status = 'ENTRETIEN' AND i.scheduled_at > ?""", rs -> {
            deadlines.add(new Deadline("ENTRETIEN", "Entretien – " + rs.getString(2), Sql.instant(rs, "scheduled_at"),
                    null, "/etudiant/candidatures"));
        }, actor.id(), Sql.utc(now));

        // D05 : tous les stages non annulés de l'année, par identifiant stable (plus de « dernier » arbitraire).
        List<Map<String, Object>> rows = jdbc.query("""
                SELECT g.id, g.status, g.reference, c.name, g.start_date, g.end_date, ta.full_name AS tutor,
                       supa.full_name AS supervisor, d.id AS defense_id, d.status AS defense_status, d.starts_at,
                       (SELECT COUNT(*) FROM progress_report r WHERE r.agreement_id = g.id AND r.kind = 'AVANCEMENT') AS reports,
                       (SELECT MAX(r.submitted_at) FROM progress_report r WHERE r.agreement_id = g.id AND r.kind = 'AVANCEMENT') AS last_report,
                       (SELECT COUNT(*) FROM progress_report r WHERE r.agreement_id = g.id AND r.kind = 'FINAL') AS final_report,
                       g.offer_type, g.year_id
                FROM agreement g JOIN company c ON c.id = g.company_id
                LEFT JOIN account ta ON ta.id = g.tutor_account_id
                LEFT JOIN supervision s ON s.agreement_id = g.id AND s.ended_at IS NULL
                LEFT JOIN account supa ON supa.id = s.teacher_id
                LEFT JOIN defense d ON d.agreement_id = g.id
                WHERE g.student_id = ? AND g.year_id = ? AND g.status <> 'ANNULEE'
                ORDER BY g.start_date, g.id""", (rs, i) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", rs.getLong("id"));
            m.put("status", rs.getString("status"));
            m.put("reference", rs.getString("reference"));
            m.put("company", rs.getString("name"));
            m.put("start", Sql.date(rs, "start_date"));
            m.put("end", Sql.date(rs, "end_date"));
            m.put("tutor", rs.getString("tutor"));
            m.put("supervisor", rs.getString("supervisor"));
            m.put("defenseId", Sql.longOrNull(rs, "defense_id"));
            m.put("defenseStatus", rs.getString("defense_status"));
            m.put("defenseAt", Sql.instant(rs, "starts_at"));
            m.put("reports", rs.getInt("reports"));
            m.put("lastReport", Sql.instant(rs, "last_report"));
            m.put("finalReport", rs.getInt("final_report") > 0);
            m.put("type", rs.getString("offer_type"));
            m.put("yearId", rs.getLong("year_id"));
            return m;
        }, actor.id(), year.id());

        List<InternshipSummary> internships = new ArrayList<>();
        LocalDate today = time.today();
        for (Map<String, Object> g : rows) {
            internships.add(summary(g, rules, today, now));
        }
        internships.forEach(i -> deadlines.addAll(i.deadlines()));
        deadlines.sort(Comparator.comparing(d -> d.at() != null ? d.at() : time.startOfDay(d.date())));
        // Action prioritaire : le stage dont l'échéance est la plus proche, sinon le plus récent.
        InternshipSummary primary = internships.stream()
                .filter(i -> !i.deadlines().isEmpty())
                .min(Comparator.comparing(i -> {
                    Deadline d = i.deadlines().getFirst();
                    return d.at() != null ? d.at() : time.startOfDay(d.date());
                }))
                .orElse(internships.isEmpty() ? null : internships.getLast());
        InternshipSummary p = primary;
        return new StudentDashboard(year.label(), byStatus, active, rules.get(RuleKey.MAX_ACTIVE_APPLICATIONS),
                proposals, rules.get(RuleKey.CONFIRMATION_DAYS), p == null ? null : p.agreementId(),
                p == null ? null : p.status(), p == null ? null : p.reference(), p == null ? null : p.companyName(),
                p == null ? null : p.startDate(), p == null ? null : p.endDate(), p == null ? null : p.supervisorName(),
                p == null ? null : p.tutorName(), p == null ? 0 : p.reportsCount(), p != null && p.finalReport(),
                p == null ? null : p.defenseId(), p == null ? null : p.defenseStatus(), p == null ? null : p.defenseAt(),
                p == null ? null : p.finalGrade(), p == null ? null : p.mention(), deadlines,
                p == null ? null : p.admitted(), internships);
    }

    private InternshipSummary summary(Map<String, Object> g, ParameterService.Rules rules, LocalDate today, Instant now) {
        long gid = (Long) g.get("id");
        LocalDate start = (LocalDate) g.get("start");
        LocalDate end = (LocalDate) g.get("end");
        String status = (String) g.get("status");
        String type = (String) g.get("type");
        String dossier = "/dossiers/" + gid;
        List<Deadline> own = new ArrayList<>();
        String suffix = " – " + g.get("company");
        if ("SIGNEE".equals(status)) {
            if (!today.isAfter(end)) {
                Instant last = (Instant) g.get("lastReport");
                LocalDate ref = last == null ? start : time.dateOf(last);
                LocalDate due = ref.plusDays(rules.get(RuleKey.REPORT_INTERVAL_DAYS));
                if (due.isAfter(end)) {
                    due = end;
                }
                own.add(new Deadline("RAPPORT", "Rapport d'avancement attendu" + suffix, null, due, dossier));
            }
            if ("PFE".equals(type) && !(Boolean) g.get("finalReport")) {
                own.add(new Deadline("RAPPORT_FINAL", "Déposer le rapport final (PDF)" + suffix, null,
                        end.plusDays(rules.get(RuleKey.REPORT_GRACE_DAYS)), dossier));
            }
        } else if (!"REFUSEE".equals(status)) {
            own.add(new Deadline("CONVENTION", "Convention à signer avant le début du stage" + suffix, null, start, dossier));
        }
        Long defenseId = (Long) g.get("defenseId");
        if (g.get("defenseAt") != null && ((Instant) g.get("defenseAt")).isAfter(now)) {
            own.add(new Deadline("SOUTENANCE", "Soutenance" + suffix, (Instant) g.get("defenseAt"), null,
                    "/soutenances/" + defenseId));
        }
        own.sort(Comparator.comparing(d -> d.at() != null ? d.at() : time.startOfDay(d.date())));

        BigDecimal finalGrade = null;
        String mention = null;
        Boolean admitted = null;
        String basis;
        if ("PFE".equals(type)) {
            basis = "JURY_ET_TUTEUR";
            Map<String, Object> m = jdbc.query("""
                    SELECT m.final_grade, m.mention, m.admitted FROM minutes m JOIN defense d ON d.id = m.defense_id
                    WHERE d.agreement_id = ? ORDER BY m.version_no DESC LIMIT 1""", rs -> rs.next()
                    ? Map.<String, Object>of("grade", rs.getBigDecimal(1), "mention", rs.getString(2),
                            "admitted", rs.getBoolean(3)) : null, gid);
            if (m != null) {
                finalGrade = (BigDecimal) m.get("grade");
                mention = (String) m.get("mention");
                admitted = (Boolean) m.get("admitted");
            }
        } else {
            // D04, RG37, RG41, RG42 : hors PFE, la note finale est l'évaluation du tuteur, sans jury ni PV.
            basis = "TUTEUR";
            BigDecimal tutor = defenses.tutorExact(gid);
            if (tutor != null) {
                var r = GradeCalculator.tutorOnly(tutor, defenses.thresholds((Long) g.get("yearId")));
                finalGrade = r.finalRounded();
                mention = r.mention().name();
                admitted = r.admitted();
            }
        }
        return new InternshipSummary(gid, type, status, (String) g.get("reference"), (String) g.get("company"), start, end,
                (String) g.get("supervisor"), (String) g.get("tutor"), (Integer) g.get("reports"),
                (Boolean) g.get("finalReport"), defenseId, (String) g.get("defenseStatus"), (Instant) g.get("defenseAt"),
                finalGrade, mention, admitted, basis, own);
    }

    // -------------------------------------------------------- coordinateur

    public record Placement(long programId, String programCode, long students, long placed, BigDecimal rate) {
    }

    public record Bucket(String label, long count) {
    }

    public record PendingAgreement(long id, String studentName, String programCode, String companyName,
                                   LocalDate startDate, Instant submittedAt) {
    }

    public record CoordinatorDashboard(long yearId, String yearLabel, boolean archived, List<Long> programIds,
                                       Map<String, Long> offersByStatus, long publishedOffers, long pendingOffers,
                                       long pendingCompanies, List<Placement> placement, List<Bucket> sectors,
                                       List<Bucket> cities, long pendingAgreementsCount,
                                       List<PendingAgreement> pendingAgreements, Map<String, Long> agreementsByStatus,
                                       List<AccountQueries.TeacherLoad> supervisorLoad, long upcomingDefenses) {
    }

    /** Filières autorisées, éventuellement restreintes à une filière demandée (404 hors périmètre). */
    public Set<Long> programScope(Actor actor, Long programId) {
        actor.require(Role.COORDINATEUR);
        Set<Long> mine = scopes.coordinatorPrograms(actor.id());
        if (programId == null) {
            return mine;
        }
        if (!mine.contains(programId)) {
            throw BusinessException.notFound("Filière");
        }
        return Set.of(programId);
    }

    /** F7.3, RG47 : agrégations SQL sur l'année choisie et les filières du coordinateur. */
    public CoordinatorDashboard coordinator(Actor actor, Long yearId, Long programId) {
        Set<Long> programs = new TreeSet<>(programScope(actor, programId));
        var year = yearId == null ? years.current() : years.get(yearId);
        if (programs.isEmpty()) {
            return new CoordinatorDashboard(year.id(), year.label(), year.archived(), List.of(), Map.of(), 0, 0, 0,
                    List.of(), List.of(), List.of(), 0, List.of(), Map.of(), List.of(), 0);
        }
        String in = Sql.placeholders(programs);
        List<Object> yp = new ArrayList<>();
        yp.add(year.id());
        yp.addAll(programs);
        String offerScope = "FROM offer o WHERE o.year_id = ? AND EXISTS (SELECT 1 FROM offer_program op "
                + "WHERE op.offer_id = o.id AND op.program_id IN (" + in + "))";
        Map<String, Long> offersByStatus = new LinkedHashMap<>();
        jdbc.query("SELECT o.status, COUNT(*) " + offerScope + " GROUP BY o.status ORDER BY o.status",
                rs -> {
                    offersByStatus.put(rs.getString(1), rs.getLong(2));
                }, yp.toArray());
        long published = offersByStatus.getOrDefault("PUBLIEE", 0L);
        // D02 : décisions personnelles restantes, même définition que la file de validation ; le nombre global
        // d'offres EN_ATTENTE reste disponible dans offersByStatus.
        long pendingOffers = offerQueries.countPendingDecisions(actor, year.id(), programId);
        long pendingCompanies = count("SELECT COUNT(*) FROM company WHERE validation_status = 'EN_ATTENTE'");

        // RG47 : étudiants distincts avec convention signée / étudiants inscrits dans la filière pour l'année.
        List<Placement> placement = jdbc.query("""
                SELECT p.id, p.code, COUNT(DISTINCT e.student_id) AS students,
                       COUNT(DISTINCT CASE WHEN g.id IS NOT NULL THEN e.student_id END) AS placed
                FROM program p
                LEFT JOIN enrollment e ON e.program_id = p.id AND e.year_id = ?
                LEFT JOIN agreement g ON g.student_id = e.student_id AND g.year_id = e.year_id
                                      AND g.program_id = p.id AND g.status = 'SIGNEE'
                WHERE p.id IN (""" + in + ") GROUP BY p.id, p.code ORDER BY p.code",
                (rs, i) -> {
                    long students = rs.getLong(3);
                    long placed = rs.getLong(4);
                    return new Placement(rs.getLong(1), rs.getString(2), students, placed, students == 0 ? null
                            : BigDecimal.valueOf(placed * 100L).divide(BigDecimal.valueOf(students), 1, RoundingMode.HALF_UP));
                }, yp.toArray());
        // F7.3 : les graphiques portent sur le même périmètre que l'indicateur « Offres publiées » (statut PUBLIEE).
        List<Bucket> sectors = jdbc.query("SELECT c.sector, COUNT(*) " + offerScope.replace("FROM offer o",
                        "FROM offer o JOIN company c ON c.id = o.company_id")
                        + " AND o.status = 'PUBLIEE' GROUP BY c.sector ORDER BY COUNT(*) DESC, c.sector",
                (rs, i) -> new Bucket(rs.getString(1), rs.getLong(2)), yp.toArray());
        List<Bucket> cities = jdbc.query("SELECT o.city, COUNT(*) " + offerScope
                        + " AND o.status = 'PUBLIEE' GROUP BY o.city ORDER BY COUNT(*) DESC, o.city",
                (rs, i) -> new Bucket(rs.getString(1), rs.getLong(2)), yp.toArray());
        Map<String, Long> agreementsByStatus = new LinkedHashMap<>();
        jdbc.query("SELECT status, COUNT(*) FROM agreement WHERE year_id = ? AND program_id IN (" + in + ") "
                + "GROUP BY status ORDER BY status", rs -> {
            agreementsByStatus.put(rs.getString(1), rs.getLong(2));
        }, yp.toArray());
        List<PendingAgreement> pending = jdbc.query("""
                SELECT g.id, a.full_name, p.code, c.name, g.start_date, g.submitted_at FROM agreement g
                JOIN account a ON a.id = g.student_id JOIN program p ON p.id = g.program_id JOIN company c ON c.id = g.company_id
                WHERE g.year_id = ? AND g.status = 'A_VALIDER' AND g.program_id IN (""" + in + """
                ) ORDER BY g.start_date, g.id LIMIT 10""",
                (rs, i) -> new PendingAgreement(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        Sql.date(rs, "start_date"), Sql.instant(rs, "submitted_at")), yp.toArray());
        List<Object> upArgs = new ArrayList<>(yp);
        upArgs.add(Sql.utc(time.now()));
        long upcoming = count("SELECT COUNT(*) FROM defense WHERE year_id = ? AND program_id IN (" + in + ") "
                + "AND status = 'PLANIFIEE' AND starts_at > ?", upArgs.toArray());
        int max = parameters.rules(year.id()).get(RuleKey.MAX_SUPERVISED);
        return new CoordinatorDashboard(year.id(), year.label(), year.archived(), List.copyOf(programs), offersByStatus,
                published, pendingOffers, pendingCompanies, placement, sectors, cities,
                agreementsByStatus.getOrDefault("A_VALIDER", 0L), pending, agreementsByStatus,
                accounts.teacherLoads(year.id(), max), upcoming);
    }

    // -------------------------------------------------------------- exports

    public record Export(String filename, byte[] content) {
    }

    /** F7.4 : étudiants sans stage, conventions, soutenances (CSV pour Excel, formules neutralisées). */
    public Export export(Actor actor, String list, Long yearId, Long programId) {
        Set<Long> programs = new TreeSet<>(programScope(actor, programId));
        var year = yearId == null ? years.current() : years.get(yearId);
        if (programs.isEmpty()) {
            throw BusinessException.forbidden("Aucune filière rattachée à ce compte.");
        }
        String in = Sql.placeholders(programs);
        List<Object> args = new ArrayList<>();
        args.add(year.id());
        args.addAll(programs);
        return switch (list) {
            case "students-without-internship" -> new Export("etudiants-sans-stage-" + year.label() + ".csv", Csv.build(
                    List.of("Numéro", "Nom", "E-mail", "Filière", "Niveau", "Candidatures actives", "État du dossier"),
                    jdbc.query("""
                            SELECT s.student_number, a.full_name, a.email, p.code, e.level,
                                   (SELECT COUNT(*) FROM application x WHERE x.student_id = e.student_id AND x.year_id = e.year_id
                                     AND x.status IN (""" + ApplicationStatus.ACTIVE_SQL + """
                                     )) AS active_apps,
                                   (SELECT g.status FROM agreement g WHERE g.student_id = e.student_id AND g.year_id = e.year_id
                                     AND g.status <> 'ANNULEE' ORDER BY g.id DESC LIMIT 1) AS agreement_status
                            FROM enrollment e JOIN account a ON a.id = e.student_id JOIN student s ON s.account_id = e.student_id
                            JOIN program p ON p.id = e.program_id
                            WHERE e.year_id = ? AND e.program_id IN (""" + in + """
                            ) AND NOT EXISTS (SELECT 1 FROM agreement g WHERE g.student_id = e.student_id
                                              AND g.year_id = e.year_id AND g.status = 'SIGNEE')
                            ORDER BY p.code, a.full_name, a.id""",
                            (rs, i) -> List.<Object>of(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                                    rs.getInt(5), rs.getLong(6), rs.getString(7) == null ? "Sans convention"
                                            : rs.getString(7)), args.toArray())));
            case "agreements" -> new Export("conventions-" + year.label() + ".csv", Csv.build(
                    List.of("Référence", "État", "Type", "Étudiant", "Filière", "Entreprise", "Ville", "Sujet", "Début",
                            "Fin", "Tuteur", "Encadrant", "Gratification mensuelle"),
                    jdbc.query("""
                            SELECT g.reference, g.status, g.offer_type, a.full_name, p.code, c.name, c.city, g.subject,
                                   g.start_date, g.end_date, ta.full_name, supa.full_name, g.monthly_stipend
                            FROM agreement g JOIN account a ON a.id = g.student_id JOIN program p ON p.id = g.program_id
                            JOIN company c ON c.id = g.company_id LEFT JOIN account ta ON ta.id = g.tutor_account_id
                            LEFT JOIN supervision s ON s.agreement_id = g.id AND s.ended_at IS NULL
                            LEFT JOIN account supa ON supa.id = s.teacher_id
                            WHERE g.year_id = ? AND g.program_id IN (""" + in + ") ORDER BY p.code, a.full_name, g.id",
                            (rs, i) -> row(rs, 13), args.toArray())));
            case "defenses" -> new Export("soutenances-" + year.label() + ".csv", Csv.build(
                    List.of("Convention", "Étudiant", "Filière", "État", "Début", "Salle", "Président", "Encadrant",
                            "Membre", "Note finale", "Mention"),
                    jdbc.query("""
                            SELECT g.reference, a.full_name, p.code, d.status,
                                   d.starts_at,
                                   r.code,
                                   (SELECT x.full_name FROM jury_member j JOIN account x ON x.id = j.teacher_id
                                     WHERE j.defense_id = d.id AND j.jury_role = 'PRESIDENT' LIMIT 1),
                                   (SELECT x.full_name FROM jury_member j JOIN account x ON x.id = j.teacher_id
                                     WHERE j.defense_id = d.id AND j.jury_role = 'ENCADRANT' LIMIT 1),
                                   (SELECT x.full_name FROM jury_member j JOIN account x ON x.id = j.teacher_id
                                     WHERE j.defense_id = d.id AND j.jury_role = 'MEMBRE' LIMIT 1),
                                   (SELECT m.final_grade FROM minutes m WHERE m.defense_id = d.id ORDER BY m.version_no DESC LIMIT 1),
                                   (SELECT m.mention FROM minutes m WHERE m.defense_id = d.id ORDER BY m.version_no DESC LIMIT 1)
                            FROM defense d JOIN agreement g ON g.id = d.agreement_id JOIN account a ON a.id = g.student_id
                            JOIN program p ON p.id = g.program_id LEFT JOIN room r ON r.id = d.room_id
                            WHERE d.year_id = ? AND d.program_id IN (""" + in + ") ORDER BY d.starts_at IS NULL, d.starts_at, d.id",
                            (rs, i) -> {
                                List<Object> r = row(rs, 11);
                                Instant at = Sql.instant(rs, "starts_at");
                                r.set(4, at == null ? null : LOCAL.format(time.local(at)));
                                return r;
                            }, args.toArray())));
            default -> throw BusinessException.notFound("Liste d'export");
        };
    }

    private static List<Object> row(java.sql.ResultSet rs, int columns) throws java.sql.SQLException {
        List<Object> out = new ArrayList<>(columns);
        for (int c = 1; c <= columns; c++) {
            out.add(rs.getObject(c));
        }
        return out;
    }

    private long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }
}
