package ma.ensa.stageensa.offers;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import ma.ensa.stageensa.accounts.Scopes;
import ma.ensa.stageensa.shared.Sql;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.security.Role;
import ma.ensa.stageensa.shared.time.SchoolTime;
import ma.ensa.stageensa.shared.year.YearService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Lectures des offres : catalogue (F2.4, RG11), détail et listes de travail, filtrées par périmètre (RG6). */
@Service
public class OfferQueries {

    private final JdbcTemplate jdbc;
    private final SchoolTime time;
    private final YearService years;
    private final Scopes scopes;

    public OfferQueries(JdbcTemplate jdbc, SchoolTime time, YearService years, Scopes scopes) {
        this.jdbc = jdbc;
        this.time = time;
        this.years = years;
        this.scopes = scopes;
    }

    public record OfferCard(long id, String title, String type, String city, int durationMonths, LocalDate startDate,
                            LocalDate endDate, LocalDate deadline, int places, int available, long companyId,
                            String companyName, String sector, List<String> skills, List<String> programs,
                            String status, Long myApplicationId, String myApplicationStatus) {
    }

    public record CatalogPage(List<OfferCard> items, int page, int size, long total, Facets facets,
                              boolean finalYear, String programCode) {
    }

    public record Facets(List<String> cities, List<Map<String, Object>> companies, List<String> skills) {
    }

    private static final String RESERVED = """
            (SELECT COUNT(*) FROM application ra WHERE ra.offer_id = o.id AND (ra.status = 'CONFIRMEE'
              OR (ra.status = 'ACCEPTEE' AND ra.expires_at > ?)))""";

    private static final String CARD_COLUMNS = """
            o.id, o.title, o.type, o.city, o.duration_months, o.start_date, o.end_date, o.deadline, o.places,
            c.id AS company_id, c.name AS company_name, c.sector, o.status,
            (SELECT GROUP_CONCAT(s.skill ORDER BY s.skill SEPARATOR '|') FROM offer_skill s WHERE s.offer_id = o.id) AS skills,
            (SELECT GROUP_CONCAT(p.code ORDER BY p.code SEPARATOR '|') FROM offer_program op JOIN program p ON p.id = op.program_id
              WHERE op.offer_id = o.id) AS programs,
            """;

    private OfferCard card(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new OfferCard(rs.getLong("id"), rs.getString("title"), rs.getString("type"), rs.getString("city"),
                rs.getInt("duration_months"), Sql.date(rs, "start_date"), Sql.date(rs, "end_date"),
                Sql.date(rs, "deadline"), rs.getInt("places"), Math.max(0, rs.getInt("places") - rs.getInt("reserved")),
                rs.getLong("company_id"), rs.getString("company_name"), rs.getString("sector"),
                split(rs.getString("skills")), split(rs.getString("programs")), rs.getString("status"),
                Sql.longOrNull(rs, "my_application_id"), rs.getString("my_application_status"));
    }

    private record StudentContext(long enrollmentId, long yearId, long programId, String programCode,
                                  boolean finalYear) {
    }

    private StudentContext studentContext(Actor actor) {
        actor.require(Role.ETUDIANT);
        YearService.Year year = years.current();
        List<StudentContext> found = jdbc.query("""
                SELECT e.id, e.year_id, e.program_id, p.code, e.final_year FROM enrollment e
                JOIN program p ON p.id = e.program_id WHERE e.student_id = ? AND e.year_id = ?""",
                (rs, i) -> new StudentContext(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getString(4),
                        rs.getBoolean(5)), actor.id(), year.id());
        if (found.isEmpty()) {
            throw BusinessException.conflict("NOT_ENROLLED", "Aucune inscription pour l'année courante.");
        }
        return found.get(0);
    }

    /** Catalogue étudiant : offres publiées non échues de sa filière, recherche, filtres et pagination. */
    public CatalogPage catalog(Actor actor, String q, String type, String city, Long companyId, String skill,
                               int page, int size) {
        StudentContext ctx = studentContext(actor);
        LocalDate today = time.today();
        // Espace initial explicite : un bloc de texte supprimerait l'indentation et collerait WHERE au FROM.
        StringBuilder where = new StringBuilder(" WHERE o.status = 'PUBLIEE' AND o.deadline >= ? AND o.year_id = ?"
                + " AND EXISTS (SELECT 1 FROM offer_program op WHERE op.offer_id = o.id AND op.program_id = ?)");
        List<Object> args = new ArrayList<>(List.of(today, ctx.yearId(), ctx.programId()));
        if (q != null && !q.isBlank()) {
            where.append(" AND (o.title LIKE ? OR o.description LIKE ? OR c.name LIKE ?)");
            String like = "%" + q.trim() + "%";
            args.addAll(List.of(like, like, like));
        }
        if (type != null && !type.isBlank()) {
            where.append(" AND o.type = ?");
            args.add(type);
        }
        if (city != null && !city.isBlank()) {
            where.append(" AND o.city = ?");
            args.add(city);
        }
        if (companyId != null) {
            where.append(" AND o.company_id = ?");
            args.add(companyId);
        }
        if (skill != null && !skill.isBlank()) {
            where.append(" AND EXISTS (SELECT 1 FROM offer_skill s2 WHERE s2.offer_id = o.id AND s2.skill = ?)");
            args.add(skill);
        }
        String from = " FROM offer o JOIN company c ON c.id = o.company_id";
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + from + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>();
        pageArgs.add(Sql.utc(time.now()));
        pageArgs.add(actor.id());
        pageArgs.add(actor.id());
        pageArgs.addAll(args);
        pageArgs.add(size);
        pageArgs.add(page * size);
        List<OfferCard> items = jdbc.query("SELECT " + CARD_COLUMNS + RESERVED + """
                 AS reserved,
                (SELECT a.id FROM application a WHERE a.offer_id = o.id AND a.student_id = ?) AS my_application_id,
                (SELECT a.status FROM application a WHERE a.offer_id = o.id AND a.student_id = ?) AS my_application_status
                """ + from + where + " ORDER BY o.deadline, o.id LIMIT ? OFFSET ?", (rs, i) -> card(rs),
                pageArgs.toArray());
        String base = from + " WHERE o.status = 'PUBLIEE' AND o.deadline >= ? AND o.year_id = ? AND EXISTS "
                + "(SELECT 1 FROM offer_program op WHERE op.offer_id = o.id AND op.program_id = ?)";
        Object[] baseArgs = {today, ctx.yearId(), ctx.programId()};
        Facets facets = new Facets(
                jdbc.queryForList("SELECT DISTINCT o.city" + base + " ORDER BY o.city", String.class, baseArgs),
                jdbc.queryForList("SELECT DISTINCT c.id, c.name" + base + " ORDER BY c.name", baseArgs),
                jdbc.queryForList("SELECT DISTINCT s.skill" + base.replace(" WHERE", " JOIN offer_skill s ON s.offer_id = o.id WHERE")
                        + " ORDER BY s.skill", String.class, baseArgs));
        return new CatalogPage(items, page, size, total == null ? 0 : total, facets, ctx.finalYear(),
                ctx.programCode());
    }

    public record Review(String program, int round, String decision, String reason, String coordinator,
                         Instant decidedAt) {
    }

    public record OfferDetail(long id, String title, String description, String additionalInfo, String type,
                              int durationMonths, LocalDate startDate, LocalDate endDate, LocalDate deadline,
                              String city, String location, int places, int reserved, String status, int reviewRound,
                              String refusalReason, String closedReason, long companyId, String companyName,
                              String sector, String companyCity, List<Long> programIds, List<String> programs,
                              List<String> skills, List<Review> reviews, Map<String, Long> applicationCounts,
                              Eligibility eligibility, Long myApplicationId, String yearLabel, boolean yearArchived) {
    }

    public record Eligibility(boolean eligible, String reason) {
    }

    /** Détail avec contrôle de visibilité selon le rôle ; hors périmètre : 404. */
    public OfferDetail detail(Actor actor, long offerId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT o.*, c.name AS company_name, c.sector, c.city AS company_city, y.label AS year_label,
                       y.status AS year_status
                FROM offer o JOIN company c ON c.id = o.company_id JOIN academic_year y ON y.id = o.year_id
                WHERE o.id = ?""", offerId);
        if (rows.isEmpty()) {
            throw BusinessException.notFound("Offre");
        }
        Map<String, Object> o = rows.get(0);
        List<Long> programIds = jdbc.queryForList("SELECT program_id FROM offer_program WHERE offer_id = ? ORDER BY program_id",
                Long.class, offerId);
        String status = (String) o.get("status");
        LocalDate deadline = toDate(o.get("deadline"));
        Eligibility eligibility = null;
        Long myApplication = null;
        switch (actor.role()) {
            case ETUDIANT -> {
                myApplication = jdbc.query("SELECT id FROM application WHERE offer_id = ? AND student_id = ?",
                        rs -> rs.next() ? rs.getLong(1) : null, offerId, actor.id());
                StudentContext ctx = studentContext(actor);
                boolean visible = "PUBLIEE".equals(status) && !deadline.isBefore(time.today())
                        && programIds.contains(ctx.programId());
                if (!visible && myApplication == null) {
                    throw BusinessException.notFound("Offre");
                }
                eligibility = eligibility(ctx, (String) o.get("type"), programIds, visible);
            }
            case ENTREPRISE -> {
                Scopes.Membership m = scopes.requireMembership(actor);
                if (m.companyId() != ((Number) o.get("company_id")).longValue()) {
                    throw BusinessException.notFound("Offre");
                }
            }
            case COORDINATEUR -> {
                Set<Long> mine = scopes.coordinatorPrograms(actor.id());
                if (programIds.stream().noneMatch(mine::contains)) {
                    throw BusinessException.notFound("Offre");
                }
            }
            case ENSEIGNANT -> throw BusinessException.notFound("Offre");
        }
        boolean staff = actor.role() != Role.ETUDIANT;
        List<Review> reviews = staff ? jdbc.query("""
                SELECT p.code, r.review_round, r.decision, r.reason, a.full_name, r.decided_at FROM offer_review r
                JOIN program p ON p.id = r.program_id JOIN account a ON a.id = r.coordinator_id
                WHERE r.offer_id = ? ORDER BY r.review_round DESC, r.decided_at DESC""",
                (rs, i) -> new Review(rs.getString(1), rs.getInt(2), rs.getString(3), rs.getString(4), rs.getString(5),
                        Sql.instant(rs, "decided_at")), offerId) : List.of();
        Map<String, Long> counts = new java.util.LinkedHashMap<>();
        if (staff) {
            jdbc.query("SELECT status, COUNT(*) FROM application WHERE offer_id = ? GROUP BY status",
                    rs -> { counts.put(rs.getString(1), rs.getLong(2)); }, offerId);
        }
        Long reserved = jdbc.queryForObject("""
                SELECT COUNT(*) FROM application WHERE offer_id = ? AND (status = 'CONFIRMEE'
                  OR (status = 'ACCEPTEE' AND expires_at > ?))""", Long.class, offerId, Sql.utc(time.now()));
        List<String> programs = jdbc.queryForList("""
                SELECT p.code FROM offer_program op JOIN program p ON p.id = op.program_id WHERE op.offer_id = ?
                ORDER BY p.code""", String.class, offerId);
        List<String> skills = jdbc.queryForList("SELECT skill FROM offer_skill WHERE offer_id = ? ORDER BY skill",
                String.class, offerId);
        return new OfferDetail(offerId, (String) o.get("title"), (String) o.get("description"),
                (String) o.get("additional_info"), (String) o.get("type"), ((Number) o.get("duration_months")).intValue(),
                toDate(o.get("start_date")), toDate(o.get("end_date")), deadline, (String) o.get("city"),
                (String) o.get("location"), ((Number) o.get("places")).intValue(), reserved == null ? 0 : reserved.intValue(),
                status, ((Number) o.get("review_round")).intValue(), (String) o.get("refusal_reason"),
                (String) o.get("closed_reason"), ((Number) o.get("company_id")).longValue(),
                (String) o.get("company_name"), (String) o.get("sector"), (String) o.get("company_city"), programIds,
                programs, skills, reviews, counts, eligibility, myApplication, (String) o.get("year_label"),
                "ARCHIVED".equals(o.get("year_status")));
    }

    private Eligibility eligibility(StudentContext ctx, String type, List<Long> programIds, boolean visible) {
        if (!visible) {
            return new Eligibility(false, "Cette offre n'accepte plus de candidatures.");
        }
        if (!programIds.contains(ctx.programId())) {
            return new Eligibility(false, "Cette offre ne s'adresse pas à votre filière.");
        }
        if ("PFE".equals(type) && !ctx.finalYear()) {
            return new Eligibility(false, "Les offres de PFE sont réservées aux étudiants de dernière année.");
        }
        return new Eligibility(true, null);
    }

    public record CompanyOfferRow(long id, String title, String type, String status, LocalDate deadline,
                                  LocalDate startDate, int places, int reserved, long applications, long pending,
                                  String refusalReason, String yearLabel) {
    }

    /** Offres de l'entreprise du compte (responsable : toutes ; tuteur : aucune gestion d'offre). */
    public List<CompanyOfferRow> companyOffers(Actor actor, String status) {
        Scopes.Membership m = scopes.requireMembership(actor);
        return jdbc.query("""
                SELECT o.id, o.title, o.type, o.status, o.deadline, o.start_date, o.places, o.refusal_reason, y.label,
                  (SELECT COUNT(*) FROM application a WHERE a.offer_id = o.id AND (a.status = 'CONFIRMEE'
                     OR (a.status = 'ACCEPTEE' AND a.expires_at > ?))) AS reserved,
                  (SELECT COUNT(*) FROM application a WHERE a.offer_id = o.id) AS applications,
                  (SELECT COUNT(*) FROM application a WHERE a.offer_id = o.id AND a.status IN ('SOUMISE','EN_EXAMEN','ENTRETIEN')) AS pending
                FROM offer o JOIN academic_year y ON y.id = o.year_id
                WHERE o.company_id = ? AND (? IS NULL OR o.status = ?)
                ORDER BY FIELD(o.status, 'REFUSEE','BROUILLON','EN_ATTENTE','PUBLIEE','CLOTUREE'), o.deadline DESC, o.id DESC""",
                (rs, i) -> new CompanyOfferRow(rs.getLong("id"), rs.getString("title"), rs.getString("type"),
                        rs.getString("status"), Sql.date(rs, "deadline"), Sql.date(rs, "start_date"),
                        rs.getInt("places"), rs.getInt("reserved"), rs.getLong("applications"), rs.getLong("pending"),
                        rs.getString("refusal_reason"), rs.getString("label")),
                Sql.utc(time.now()), m.companyId(), status, status);
    }

    public record PendingOffer(long id, String title, String type, String companyName, String companyStatus,
                               LocalDate deadline, LocalDate startDate, int durationMonths, int places,
                               List<String> programs, List<String> myPendingPrograms, int round) {
    }

    /** File de validation du coordinateur : offres en attente ciblant ses filières sans décision de sa part. */
    public record PendingPage(List<PendingOffer> items, int page, int size, long total) {
    }

    /** Toutes les décisions restantes, toutes années confondues (contrat historique de GET /pending). */
    public List<PendingOffer> pendingForCoordinator(Actor actor) {
        return pendingDecisions(actor, null, null, 0, Integer.MAX_VALUE).items();
    }

    /**
     * F2.3, D02 : définition unique des décisions restantes d'un coordinateur, partagée par la file et le tableau
     * de bord. Une offre EN_ATTENTE y figure si au moins une de ses filières, parmi celles du coordinateur (et la
     * filière choisie), n'a pas encore de vote pour le tour courant. Filtre avant pagination, tri stable.
     */
    public PendingPage pendingDecisions(Actor actor, Long yearId, Long programId, int page, int size) {
        Set<Long> selected = selectedPrograms(actor, programId);
        int p = Math.max(page, 0);
        int s = Math.max(1, size);
        if (selected.isEmpty()) {
            return new PendingPage(List.of(), p, s, 0);
        }
        List<Object> args = new ArrayList<>();
        String where = pendingWhere(selected, yearId, args);
        long total = jdbc.queryForObject("SELECT COUNT(*) FROM offer o " + where, Long.class, args.toArray());
        List<Object> rowArgs = new ArrayList<>(selected);
        rowArgs.addAll(args);
        rowArgs.add(s);
        rowArgs.add((long) p * s);
        List<PendingOffer> items = jdbc.query("""
                SELECT o.id, o.title, o.type, c.name, c.validation_status, o.deadline, o.start_date, o.duration_months,
                       o.places, o.review_round,
                       (SELECT GROUP_CONCAT(p.code ORDER BY p.code SEPARATOR '|') FROM offer_program op
                          JOIN program p ON p.id = op.program_id WHERE op.offer_id = o.id) AS programs,
                       (SELECT GROUP_CONCAT(p.code ORDER BY p.code SEPARATOR '|') FROM offer_program op
                          JOIN program p ON p.id = op.program_id
                          WHERE op.offer_id = o.id AND op.program_id IN (""" + Sql.placeholders(selected) + """
                            ) AND NOT EXISTS (SELECT 1 FROM offer_review r WHERE r.offer_id = o.id
                            AND r.program_id = op.program_id AND r.review_round = o.review_round)) AS mine
                FROM offer o JOIN company c ON c.id = o.company_id """ + where + """
                 ORDER BY o.submitted_at, o.id LIMIT ? OFFSET ?""",
                (rs, i) -> new PendingOffer(rs.getLong("id"), rs.getString("title"), rs.getString("type"),
                        rs.getString("name"), rs.getString("validation_status"), Sql.date(rs, "deadline"),
                        Sql.date(rs, "start_date"), rs.getInt("duration_months"), rs.getInt("places"),
                        split(rs.getString("programs")), split(rs.getString("mine")), rs.getInt("review_round")),
                rowArgs.toArray());
        return new PendingPage(items, p, s, total);
    }

    /** Même définition que {@link #pendingDecisions}, pour le compteur du tableau de bord (F7.3). */
    public long countPendingDecisions(Actor actor, Long yearId, Long programId) {
        Set<Long> selected = selectedPrograms(actor, programId);
        if (selected.isEmpty()) {
            return 0;
        }
        List<Object> args = new ArrayList<>();
        String where = pendingWhere(selected, yearId, args);
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM offer o " + where, Long.class, args.toArray());
        return n == null ? 0 : n;
    }

    /** RG6 : filières du coordinateur, restreintes à la filière demandée (vide si hors périmètre). */
    private Set<Long> selectedPrograms(Actor actor, Long programId) {
        Set<Long> mine = new TreeSet<>(scopes.programsOf(actor));
        if (programId != null) {
            mine.retainAll(Set.of(programId));
        }
        return mine;
    }

    private static String pendingWhere(Set<Long> selected, Long yearId, List<Object> args) {
        StringBuilder where = new StringBuilder(" WHERE o.status = 'EN_ATTENTE'");
        if (yearId != null) {
            where.append(" AND o.year_id = ?");
            args.add(yearId);
        }
        where.append(" AND EXISTS (SELECT 1 FROM offer_program op WHERE op.offer_id = o.id AND op.program_id IN (")
                .append(Sql.placeholders(selected))
                .append(") AND NOT EXISTS (SELECT 1 FROM offer_review r WHERE r.offer_id = o.id")
                .append(" AND r.program_id = op.program_id AND r.review_round = o.review_round))");
        args.addAll(selected);
        return where.toString();
    }

    public record CoordinatorOfferRow(long id, String title, String type, String status, String companyName,
                                      String city, LocalDate deadline, int places, long applications,
                                      List<String> programs) {
    }

    /** Offres de l'année ciblant les filières du coordinateur. */
    public List<CoordinatorOfferRow> coordinatorOffers(Actor actor, long yearId, String status) {
        Set<Long> mine = scopes.programsOf(actor);
        if (mine.isEmpty()) {
            return List.of();
        }
        List<Object> args = new ArrayList<>();
        args.add(yearId);
        args.addAll(mine);
        args.add(status);
        args.add(status);
        return jdbc.query("""
                SELECT o.id, o.title, o.type, o.status, c.name, o.city, o.deadline, o.places,
                       (SELECT COUNT(*) FROM application a WHERE a.offer_id = o.id) AS applications,
                       (SELECT GROUP_CONCAT(p.code ORDER BY p.code SEPARATOR '|') FROM offer_program op
                          JOIN program p ON p.id = op.program_id WHERE op.offer_id = o.id) AS programs
                FROM offer o JOIN company c ON c.id = o.company_id
                WHERE o.year_id = ? AND EXISTS (SELECT 1 FROM offer_program op WHERE op.offer_id = o.id
                  AND op.program_id IN (""" + Sql.placeholders(mine) + """
                )) AND (? IS NULL OR o.status = ?) ORDER BY o.deadline DESC, o.id DESC LIMIT 500""",
                (rs, i) -> new CoordinatorOfferRow(rs.getLong("id"), rs.getString("title"), rs.getString("type"),
                        rs.getString("status"), rs.getString("name"), rs.getString("city"), Sql.date(rs, "deadline"),
                        rs.getInt("places"), rs.getLong("applications"), split(rs.getString("programs"))),
                args.toArray());
    }

    static List<String> split(String s) {
        return s == null || s.isEmpty() ? List.of() : Arrays.asList(s.split("\\|"));
    }

    private static LocalDate toDate(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof LocalDate d) {
            return d;
        }
        if (v instanceof java.sql.Date d) {
            return d.toLocalDate();
        }
        return LocalDate.parse(v.toString());
    }
}
