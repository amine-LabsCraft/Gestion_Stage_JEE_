package ma.ensa.stageensa.offers;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import ma.ensa.stageensa.accounts.CompanyStatus;
import ma.ensa.stageensa.accounts.Scopes;
import ma.ensa.stageensa.shared.Sql;
import ma.ensa.stageensa.shared.audit.AuditService;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.notify.NotificationService;
import ma.ensa.stageensa.shared.params.ParameterService;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.security.Role;
import ma.ensa.stageensa.shared.time.SchoolTime;
import ma.ensa.stageensa.shared.year.YearService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Module 2 : édition, soumission, modération par filière, clôture et suppression des offres (RG7 à RG14). */
@Service
public class OfferService {

    private final OfferRepository offers;
    private final Scopes scopes;
    private final YearService years;
    private final ParameterService parameters;
    private final AuditService audit;
    private final NotificationService notifications;
    private final SchoolTime time;
    private final JdbcTemplate jdbc;

    public OfferService(OfferRepository offers, Scopes scopes, YearService years, ParameterService parameters,
                        AuditService audit, NotificationService notifications, SchoolTime time, JdbcTemplate jdbc) {
        this.offers = offers;
        this.scopes = scopes;
        this.years = years;
        this.parameters = parameters;
        this.audit = audit;
        this.notifications = notifications;
        this.time = time;
        this.jdbc = jdbc;
    }

    /** F2.1, F2.2 : création en brouillon par le responsable de l'entreprise. */
    @Transactional
    public long create(Actor actor, OfferDtos.OfferInput in) {
        Scopes.Membership m = scopes.requireManager(actor);
        YearService.Year year = years.lockForMutation(years.current().id());
        Offer offer = new Offer(m.companyId(), year.id(), actor.id(), time.now());
        applyFullEdit(offer, in);
        offers.save(offer);
        audit.record(actor, "OFFRE_CREEE", "OFFRE", offer.getId(), year.id(), null, null, offer.getTitle());
        return offer.getId();
    }

    /** F2.2, RG12 : modification selon l'état. Une offre refusée corrigée revient au brouillon. */
    @Transactional
    public void update(Actor actor, long offerId, OfferDtos.OfferInput in) {
        Offer offer = ownedForUpdate(actor, offerId);
        years.lockForMutation(offer.getYearId());
        boolean wasRefused = offer.getStatus() == OfferStatus.REFUSEE;
        applyFullEdit(offer, in);
        if (wasRefused) {
            audit.record(actor, "OFFRE_CORRIGEE", "OFFRE", offerId, offer.getYearId(), null, null,
                    "Retour au brouillon après refus");
        }
    }

    /** RG12 et RG10 : seules la description complémentaire et la date limite d'une offre publiée évoluent. */
    @Transactional
    public void updatePublished(Actor actor, long offerId, OfferDtos.PublishedUpdate in) {
        Offer offer = ownedForUpdate(actor, offerId);
        years.lockForMutation(offer.getYearId());
        checkDeadline(in.deadline(), offer.getStartDate());
        offer.editPublished(in.additionalInfo(), in.deadline());
        audit.record(actor, "OFFRE_PUBLIEE_MODIFIEE", "OFFRE", offerId, offer.getYearId(), null, null,
                "Date limite : " + in.deadline());
    }

    /** F2.2, RG3 : soumission à validation, réservée à une entreprise validée. */
    @Transactional
    public void submit(Actor actor, long offerId) {
        Scopes.Membership m = scopes.requireManager(actor);
        if (m.status() != CompanyStatus.VALIDEE) {
            throw BusinessException.conflict("COMPANY_NOT_VALIDATED",
                    "Votre entreprise doit être validée par la coordination avant de soumettre une offre.");
        }
        Offer offer = ownedForUpdate(actor, offerId);
        years.lockForMutation(offer.getYearId());
        validateBusinessRules(offer.getYearId(), offer.getType(), offer.getDurationMonths(), offer.getStartDate(),
                offer.getDeadline(), offer.getProgramIds());
        offer.submit(time.now());
        audit.record(actor, "OFFRE_SOUMISE", "OFFRE", offerId, offer.getYearId(), null, null,
                "Tour " + offer.getReviewRound());
        for (Long programId : offer.getProgramIds()) {
            notifications.notifyAll(notifications.coordinatorsOf(programId),
                    "offer:" + offerId + ":round:" + offer.getReviewRound() + ":submitted", "Offre à valider",
                    "L'offre « " + offer.getTitle() + " » attend votre décision.", "/coordination/validations");
        }
    }

    /**
     * F2.3, RG7, RG9, RG45 : décision du coordinateur pour ses filières ciblées.
     * Un refus motivé renvoie l'offre à l'entreprise ; la dernière approbation la publie.
     */
    @Transactional
    public OfferStatus review(Actor actor, long offerId, boolean approve, String reason) {
        actor.require(Role.COORDINATEUR);
        lockYearOf(offerId);
        Offer offer = offers.lockById(offerId).orElseThrow(() -> BusinessException.notFound("Offre"));
        Set<Long> mine = scopes.coordinatorPrograms(actor.id());
        Set<Long> concerned = offer.getProgramIds().stream().filter(mine::contains)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (concerned.isEmpty()) {
            throw BusinessException.notFound("Offre");
        }
        years.lockForMutation(offer.getYearId());
        if (offer.getStatus() != OfferStatus.EN_ATTENTE) {
            throw BusinessException.conflict("INVALID_TRANSITION", "Cette offre n'est pas en attente de validation.");
        }
        if (!approve && (reason == null || reason.isBlank())) {
            throw BusinessException.invalidField("reason", "Le motif du refus est obligatoire.");
        }
        Set<Long> decided = new LinkedHashSet<>(jdbc.queryForList(
                "SELECT program_id FROM offer_review WHERE offer_id = ? AND review_round = ?", Long.class, offerId,
                offer.getReviewRound()));
        concerned.removeAll(decided);
        if (concerned.isEmpty()) {
            throw BusinessException.conflict("ALREADY_REVIEWED", "Vous avez déjà statué sur cette offre pour vos filières.");
        }
        Instant now = time.now();
        for (Long programId : concerned) {
            jdbc.update("""
                    INSERT INTO offer_review (offer_id, program_id, review_round, decision, reason, coordinator_id, decided_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?)""", offerId, programId, offer.getReviewRound(),
                    approve ? "APPROUVEE" : "REFUSEE", approve ? null : reason.trim(), actor.id(), Sql.utc(now));
            audit.record(actor, approve ? "OFFRE_FILIERE_APPROUVEE" : "OFFRE_REFUSEE", "OFFRE", offerId,
                    offer.getYearId(), programId, approve ? null : reason, offer.getTitle());
        }
        List<Long> managers = managersOf(offer.getCompanyId());
        if (!approve) {
            offer.refuse(reason);
            notifications.notifyAll(managers, "offer:" + offerId + ":round:" + offer.getReviewRound() + ":refused",
                    "Offre refusée", "L'offre « " + offer.getTitle() + " » est refusée. Motif : " + reason.trim()
                            + ". Vous pouvez la corriger puis la soumettre à nouveau.", "/entreprise/offres/" + offerId);
            return offer.getStatus();
        }
        Long approvedPrograms = jdbc.queryForObject("""
                SELECT COUNT(DISTINCT program_id) FROM offer_review WHERE offer_id = ? AND review_round = ?
                AND decision = 'APPROUVEE'""", Long.class, offerId, offer.getReviewRound());
        if (approvedPrograms != null && approvedPrograms >= offer.getProgramIds().size()) {
            if (!offer.getDeadline().isAfter(time.today().minusDays(1))) {
                throw BusinessException.conflict("DEADLINE_PASSED",
                        "La date limite de candidature est dépassée : l'entreprise doit la corriger.");
            }
            offer.publish(now);
            audit.record(actor, "OFFRE_PUBLIEE", "OFFRE", offerId, offer.getYearId(), null, null, offer.getTitle());
            notifications.notifyAll(managers, "offer:" + offerId + ":published", "Offre publiée",
                    "L'offre « " + offer.getTitle() + " » est validée et visible des étudiants.",
                    "/entreprise/offres/" + offerId);
        }
        return offer.getStatus();
    }

    /** Clôture manuelle par l'entreprise. */
    @Transactional
    public void close(Actor actor, long offerId) {
        Offer offer = ownedForUpdate(actor, offerId);
        years.lockForMutation(offer.getYearId());
        offer.close("MANUELLE", time.now());
        audit.record(actor, "OFFRE_CLOTUREE", "OFFRE", offerId, offer.getYearId(), null, "Clôture manuelle", null);
    }

    /** RG14 : une offre ayant reçu une candidature est clôturée au lieu d'être supprimée. */
    @Transactional
    public String delete(Actor actor, long offerId) {
        Offer offer = ownedForUpdate(actor, offerId);
        years.lockForMutation(offer.getYearId());
        Long applications = jdbc.queryForObject("SELECT COUNT(*) FROM application WHERE offer_id = ?", Long.class,
                offerId);
        if (applications != null && applications > 0) {
            if (offer.getStatus() == OfferStatus.PUBLIEE) {
                offer.close("SUPPRESSION_DEMANDEE", time.now());
                audit.record(actor, "OFFRE_CLOTUREE", "OFFRE", offerId, offer.getYearId(), null,
                        "Suppression demandée : candidatures existantes (RG14)", null);
                return "CLOTUREE";
            }
            throw BusinessException.conflict("OFFER_HAS_APPLICATIONS",
                    "Cette offre a reçu des candidatures : elle ne peut pas être supprimée.");
        }
        if (offer.getStatus() == OfferStatus.EN_ATTENTE) {
            throw BusinessException.conflict("OFFER_UNDER_REVIEW", "Une offre en cours de validation ne peut pas être supprimée.");
        }
        jdbc.update("DELETE FROM offer_review WHERE offer_id = ?", offerId);
        offers.delete(offer);
        audit.record(actor, "OFFRE_SUPPRIMEE", "OFFRE", offerId, offer.getYearId(), null, null, offer.getTitle());
        return "SUPPRIMEE";
    }

    /** RG13 : clôture automatique des offres dont la date limite est dépassée (années actives uniquement). */
    @Transactional
    public int closeExpired() {
        int closed = 0;
        LocalDate today = time.today();
        for (Long id : offers.findExpiredPublished(today)) {
            // Ordre du protocole : année (partagé) puis offre ; lecture JDBC pour ne pas charger l'entité avant verrou.
            Long yearId = jdbc.query("SELECT year_id FROM offer WHERE id = ?", rs -> rs.next() ? rs.getLong(1) : null, id);
            if (yearId == null || years.get(yearId).archived()) {
                continue;
            }
            years.lockForMutation(yearId);
            Offer offer = offers.lockById(id).orElse(null);
            if (offer == null || offer.getStatus() != OfferStatus.PUBLIEE || !offer.getDeadline().isBefore(today)) {
                continue;
            }
            offer.close("DATE_LIMITE", time.now());
            audit.record(Actor.system(), "OFFRE_CLOTUREE", "OFFRE", id, offer.getYearId(), null,
                    "Date limite dépassée (RG13)", null);
            notifications.notifyAll(managersOf(offer.getCompanyId()), "offer:" + id + ":closed", "Offre clôturée",
                    "L'offre « " + offer.getTitle() + " » est clôturée : la date limite est dépassée.",
                    "/entreprise/offres/" + id);
            closed++;
        }
        return closed;
    }

    /** RG13 : clôture lorsque les confirmations atteignent le nombre de places (appel sous verrou de l'offre). */
    @Transactional
    public boolean closeIfFull(Offer offer) {
        Long confirmed = jdbc.queryForObject(
                "SELECT COUNT(*) FROM application WHERE offer_id = ? AND status = 'CONFIRMEE'", Long.class,
                offer.getId());
        if (offer.getStatus() == OfferStatus.PUBLIEE && confirmed != null && confirmed >= offer.getPlaces()) {
            offer.close("COMPLETE", time.now());
            audit.record(Actor.system(), "OFFRE_CLOTUREE", "OFFRE", offer.getId(), offer.getYearId(), null,
                    "Places confirmées atteintes (RG13)", null);
            notifications.notifyAll(managersOf(offer.getCompanyId()), "offer:" + offer.getId() + ":closed",
                    "Offre complète", "L'offre « " + offer.getTitle() + " » est clôturée : toutes les places sont "
                            + "confirmées.", "/entreprise/offres/" + offer.getId());
            return true;
        }
        return false;
    }

    public List<Long> managersOf(long companyId) {
        return jdbc.queryForList("""
                SELECT m.account_id FROM company_member m JOIN account a ON a.id = m.account_id
                WHERE m.company_id = ? AND m.is_manager = 1 AND a.active = 1""", Long.class, companyId);
    }

    /** Protocole de verrouillage : l'année (partagé) avant l'offre ; une offre inconnue reste introuvable. */
    private void lockYearOf(long offerId) {
        Long yearId = jdbc.query("SELECT year_id FROM offer WHERE id = ?", rs -> rs.next() ? rs.getLong(1) : null, offerId);
        if (yearId == null) {
            throw BusinessException.notFound("Offre");
        }
        years.lockForMutation(yearId);
    }

    private Offer ownedForUpdate(Actor actor, long offerId) {
        Scopes.Membership m = scopes.requireManager(actor);
        lockYearOf(offerId);
        Offer offer = offers.lockById(offerId).orElseThrow(() -> BusinessException.notFound("Offre"));
        if (offer.getCompanyId() != m.companyId()) {
            throw BusinessException.notFound("Offre");
        }
        return offer;
    }

    private void applyFullEdit(Offer offer, OfferDtos.OfferInput in) {
        Set<Long> programIds = new LinkedHashSet<>(in.programIds());
        Long known = jdbc.queryForObject("SELECT COUNT(*) FROM program WHERE id IN (" + Sql.placeholders(programIds) + ")",
                Long.class, programIds.toArray());
        if (known == null || known != programIds.size()) {
            throw BusinessException.invalidField("programIds", "Filière inconnue.");
        }
        validateBusinessRules(offer.getYearId(), in.type(), in.durationMonths(), in.startDate(), in.deadline(),
                programIds);
        Set<String> skills = in.skills() == null ? Set.of() : in.skills().stream().map(String::trim)
                .filter(s -> !s.isEmpty()).collect(Collectors.toCollection(LinkedHashSet::new));
        offer.editAll(in.title(), in.description(), in.additionalInfo(), in.type(), in.durationMonths(),
                in.startDate(), in.deadline(), in.city(), in.location(), in.places(), programIds, skills);
    }

    /** RG8 (durée selon le type, paramétrée) et RG10 (date limite). */
    void validateBusinessRules(long yearId, OfferType type, int durationMonths, LocalDate start, LocalDate deadline,
                               Set<Long> programIds) {
        ParameterService.Rules rules = parameters.rules(yearId);
        int min = rules.durationMin(type.name());
        int max = rules.durationMax(type.name());
        if (durationMonths < min || durationMonths > max) {
            throw BusinessException.invalidField("durationMonths",
                    "Durée hors de la fourchette du type " + type + " : de " + min + " à " + max + " mois.");
        }
        checkDeadline(deadline, start);
        if (programIds.isEmpty()) {
            throw BusinessException.invalidField("programIds", "Au moins une filière est requise.");
        }
    }

    void checkDeadline(LocalDate deadline, LocalDate start) {
        LocalDate today = time.today();
        if (!deadline.isAfter(today)) {
            throw BusinessException.invalidField("deadline", "La date limite doit être postérieure à aujourd'hui.");
        }
        if (!deadline.isBefore(start)) {
            throw BusinessException.invalidField("deadline", "La date limite doit précéder la date de début du stage.");
        }
    }
}
