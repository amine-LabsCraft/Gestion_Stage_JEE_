package ma.ensa.stageensa.applications;

import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import ma.ensa.stageensa.accounts.Enrollment;
import ma.ensa.stageensa.accounts.EnrollmentRepository;
import ma.ensa.stageensa.accounts.Scopes;
import ma.ensa.stageensa.agreements.Agreement;
import ma.ensa.stageensa.agreements.AgreementRepository;
import ma.ensa.stageensa.offers.Offer;
import ma.ensa.stageensa.offers.OfferRepository;
import ma.ensa.stageensa.offers.OfferService;
import ma.ensa.stageensa.offers.OfferStatus;
import ma.ensa.stageensa.offers.OfferType;
import ma.ensa.stageensa.shared.audit.AuditService;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.files.DocumentService;
import ma.ensa.stageensa.shared.notify.NotificationService;
import ma.ensa.stageensa.shared.params.ParameterService;
import ma.ensa.stageensa.shared.params.RuleKey;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.security.Role;
import ma.ensa.stageensa.shared.time.SchoolTime;
import ma.ensa.stageensa.shared.year.YearService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Module 3 : candidature, traitement, entretien, acceptation, retrait et confirmation (RG15 à RG24).
 * Protocole de verrouillage : année (partagé), étudiant, puis offres par ID croissant.
 */
@Service
public class ApplicationService {

    private final ApplicationRepository applications;
    private final InterviewRepository interviews;
    private final OfferRepository offers;
    private final OfferService offerService;
    private final EnrollmentRepository enrollments;
    private final AgreementRepository agreements;
    private final Scopes scopes;
    private final YearService years;
    private final ParameterService parameters;
    private final DocumentService documents;
    private final NotificationService notifications;
    private final AuditService audit;
    private final SchoolTime time;
    private final JdbcTemplate jdbc;
    private final EntityManager em;

    public ApplicationService(ApplicationRepository applications, InterviewRepository interviews,
                              OfferRepository offers, OfferService offerService, EnrollmentRepository enrollments,
                              AgreementRepository agreements, Scopes scopes, YearService years,
                              ParameterService parameters, DocumentService documents,
                              NotificationService notifications, AuditService audit, SchoolTime time,
                              JdbcTemplate jdbc, EntityManager em) {
        this.applications = applications;
        this.interviews = interviews;
        this.offers = offers;
        this.offerService = offerService;
        this.enrollments = enrollments;
        this.agreements = agreements;
        this.scopes = scopes;
        this.years = years;
        this.parameters = parameters;
        this.documents = documents;
        this.notifications = notifications;
        this.audit = audit;
        this.time = time;
        this.jdbc = jdbc;
        this.em = em;
    }

    private void lockStudent(long studentId) {
        jdbc.query("SELECT account_id FROM student WHERE account_id = ? FOR UPDATE", rs -> { }, studentId);
    }

    /** F3.1 : candidature avec CV, lettre de motivation et message (RG11, RG15, RG16, RG17). */
    @Transactional
    public long apply(Actor actor, long offerId, String message, MultipartFile cv, boolean useProfileCv,
                      MultipartFile letter) {
        actor.require(Role.ETUDIANT);
        Offer offer = offers.findById(offerId).orElseThrow(() -> BusinessException.notFound("Offre"));
        years.lockForMutation(offer.getYearId());
        lockStudent(actor.id());
        em.refresh(offer);
        Enrollment enrollment = enrollments.findByStudentIdAndYearId(actor.id(), offer.getYearId())
                .orElseThrow(() -> BusinessException.notFound("Offre"));
        if (!offer.getProgramIds().contains(enrollment.getProgramId())) {
            throw BusinessException.conflict("PROGRAM_MISMATCH", "Cette offre ne s'adresse pas à votre filière.");
        }
        if (offer.getStatus() != OfferStatus.PUBLIEE || offer.getDeadline().isBefore(time.today())) {
            throw BusinessException.conflict("OFFER_NOT_OPEN", "Cette offre n'accepte plus de candidatures.");
        }
        if (offer.getType() == OfferType.PFE && !enrollment.isFinalYear()) {
            throw BusinessException.conflict("PFE_FINAL_YEAR_ONLY",
                    "Les offres de PFE sont réservées aux étudiants de dernière année.");
        }
        if (applications.existsByStudentIdAndOfferId(actor.id(), offerId)) {
            throw BusinessException.conflict("ALREADY_APPLIED", "Vous avez déjà postulé à cette offre.");
        }
        int max = parameters.rules(offer.getYearId()).get(RuleKey.MAX_ACTIVE_APPLICATIONS);
        long active = applications.countByStudentYearAndStatuses(actor.id(), offer.getYearId(), ApplicationStatus.ACTIVE);
        if (active >= max) {
            throw BusinessException.conflict("TOO_MANY_ACTIVE_APPLICATIONS",
                    "Vous avez déjà " + active + " candidatures actives (maximum " + max + "). Retirez-en une ou "
                            + "attendez une réponse.");
        }
        Long cvId;
        if (cv != null && !cv.isEmpty()) {
            cvId = documents.storeUpload("CV", cv, actor.id(), DocumentService.DEFAULT_MAX_BYTES, "cv");
        } else if (useProfileCv) {
            cvId = jdbc.query("SELECT cv_document_id FROM student WHERE account_id = ?",
                    rs -> rs.next() ? (Long) rs.getObject(1, Long.class) : null, actor.id());
            if (cvId == null) {
                throw BusinessException.invalidField("cv", "Aucun CV dans votre profil : joignez un CV au format PDF.");
            }
        } else {
            throw BusinessException.invalidField("cv", "Le CV au format PDF est obligatoire.");
        }
        long letterId = documents.storeUpload("LETTRE", letter, actor.id(), DocumentService.DEFAULT_MAX_BYTES, "letter");
        Application application;
        try {
            application = applications.saveAndFlush(new Application(actor.id(), enrollment.getId(), offerId,
                    offer.getYearId(), offer.getType().name(), message, cvId, letterId, time.now()));
        } catch (DataIntegrityViolationException e) {
            throw BusinessException.conflict("ALREADY_APPLIED", "Vous avez déjà postulé à cette offre.");
        }
        audit.record(actor, "CANDIDATURE_DEPOSEE", "CANDIDATURE", application.getId(), offer.getYearId(),
                enrollment.getProgramId(), null, offer.getTitle());
        notifications.notifyAll(offerService.managersOf(offer.getCompanyId()),
                "application:" + application.getId() + ":submitted", "Nouvelle candidature",
                actor.name() + " a postulé à « " + offer.getTitle() + " ».", "/entreprise/candidatures/" + application.getId());
        return application.getId();
    }

    private record Context(Application application, Offer offer) {
    }

    /** Candidature d'une offre de l'entreprise du compte (responsable), verrouillée. */
    private Context companyContext(Actor actor, long applicationId) {
        Scopes.Membership m = scopes.requireManager(actor);
        Application a = applications.findById(applicationId).orElseThrow(() -> BusinessException.notFound("Candidature"));
        Offer offer = offers.findById(a.getOfferId()).orElseThrow();
        if (offer.getCompanyId() != m.companyId()) {
            throw BusinessException.notFound("Candidature");
        }
        years.lockForMutation(a.getYearId());
        lockStudent(a.getStudentId());
        em.refresh(a);
        return new Context(a, offer);
    }

    /** F3.3 : mise en examen. */
    @Transactional
    public void review(Actor actor, long applicationId) {
        Context c = companyContext(actor, applicationId);
        c.application().startReview(time.now());
        notifyStudent(c, "review", "Candidature en examen",
                "Votre candidature à « " + c.offer().getTitle() + " » est en cours d'examen.");
    }

    /** F3.4, RG21 : planification ou replanification d'un entretien futur, avec notification de l'étudiant. */
    @Transactional
    public void scheduleInterview(Actor actor, long applicationId, Instant at, String location, String videoLink) {
        Context c = companyContext(actor, applicationId);
        Instant now = time.now();
        if (at == null || !at.isAfter(now)) {
            throw BusinessException.invalidField("scheduledAt", "La date de l'entretien doit être dans le futur.");
        }
        String loc = location == null || location.isBlank() ? null : location.trim();
        String link = videoLink == null || videoLink.isBlank() ? null : videoLink.trim();
        if (loc == null && link == null) {
            throw BusinessException.invalidField("location", "Indiquez un lieu ou un lien de visioconférence.");
        }
        if (link != null && !link.matches("^https://\\S+$")) {
            throw BusinessException.invalidField("videoLink", "Le lien de visioconférence doit commencer par https://.");
        }
        Interview interview = interviews.findByApplicationId(applicationId).orElse(null);
        boolean moved = interview != null && interview.getScheduledAt() != null;
        // Rejeu exact (double clic, réponse perdue) : même date, même lieu, même lien, aucun effet.
        if (moved && c.application().getStatus() == ApplicationStatus.ENTRETIEN && at.equals(interview.getScheduledAt())
                && java.util.Objects.equals(loc, interview.getLocation())
                && java.util.Objects.equals(link, interview.getVideoLink())) {
            return;
        }
        c.application().interview(now);
        if (interview == null) {
            interview = new Interview(applicationId, now);
        }
        interview.schedule(at, loc, link, now);
        interviews.save(interview);
        String when = time.local(at).toLocalDate() + " à " + time.local(at).toLocalTime().withSecond(0).withNano(0);
        // F3.4, RG21, RG44 : révision tirée des messages déjà émis (étudiant verrouillé par companyContext),
        // pour qu'un changement de lieu, de lien ou d'heure, y compris A → B → A, soit toujours annoncé.
        long revision = 1 + count("SELECT COUNT(*) FROM notification WHERE recipient_id = ? AND event_key LIKE ?",
                c.application().getStudentId(), "application:" + applicationId + ":interview:%");
        notifyStudent(c, "interview:" + at.toEpochMilli() + ":v" + revision, moved ? "Entretien modifié" : "Entretien planifié",
                "Entretien pour « " + c.offer().getTitle() + " » le " + when + " (heure de Casablanca), "
                        + (loc != null ? "lieu : " + loc : "visioconférence : " + link) + "."
                        + (moved ? " Ces informations remplacent les précédentes." : ""));
    }

    /** F3.3, RG20 : acceptation dans la limite des places ; fixe l'échéance de confirmation (RG22). */
    @Transactional
    public void accept(Actor actor, long applicationId) {
        Context c = companyContext(actor, applicationId);
        Offer offer = offers.lockById(c.offer().getId()).orElseThrow();
        em.refresh(offer);
        Instant now = time.now();
        if (offer.getStatus() != OfferStatus.PUBLIEE && offer.getStatus() != OfferStatus.CLOTUREE) {
            throw BusinessException.conflict("OFFER_NOT_OPEN", "Cette offre n'est pas publiée.");
        }
        long reserved = applications.countReserved(offer.getId(), now);
        if (reserved >= offer.getPlaces()) {
            throw BusinessException.conflict("OFFER_FULL",
                    "Toutes les places de cette offre sont déjà réservées (" + offer.getPlaces() + ").");
        }
        int days = parameters.rules(offer.getYearId()).get(RuleKey.CONFIRMATION_DAYS);
        Instant expires = now.plus(Duration.ofDays(days));
        c.application().accept(now, expires);
        audit.record(actor, "CANDIDATURE_ACCEPTEE", "CANDIDATURE", applicationId, offer.getYearId(),
                programOf(c.application()), null, offer.getTitle());
        notifyStudent(c, "accepted", "Candidature acceptée",
                "Votre candidature à « " + offer.getTitle() + " » est acceptée. Confirmez votre choix avant le "
                        + time.local(expires).toLocalDate() + ".");
    }

    /** F3.3, RG19 : refus motivé, visible de l'étudiant. */
    @Transactional
    public void reject(Actor actor, long applicationId, String reason) {
        Context c = companyContext(actor, applicationId);
        c.application().reject(reason, time.now());
        audit.record(actor, "CANDIDATURE_REFUSEE", "CANDIDATURE", applicationId, c.application().getYearId(),
                programOf(c.application()), reason, c.offer().getTitle());
        notifyStudent(c, "rejected", "Candidature refusée",
                "Votre candidature à « " + c.offer().getTitle() + " » n'est pas retenue. Motif : " + reason.trim());
    }

    /** F3.5, RG18 : retrait par l'étudiant tant que la candidature n'est pas acceptée. */
    @Transactional
    public void withdraw(Actor actor, long applicationId) {
        actor.require(Role.ETUDIANT);
        Application a = owned(actor, applicationId);
        years.lockForMutation(a.getYearId());
        lockStudent(actor.id());
        em.refresh(a);
        a.withdraw(time.now());
        Offer offer = offers.findById(a.getOfferId()).orElseThrow();
        notifications.notifyAll(offerService.managersOf(offer.getCompanyId()), "application:" + applicationId + ":withdrawn",
                "Candidature retirée", actor.name() + " a retiré sa candidature à « " + offer.getTitle() + " ».",
                "/entreprise/offres/" + offer.getId());
    }

    public record Confirmation(long agreementId, List<Long> cancelledApplicationIds, boolean alreadyConfirmed) {
    }

    /**
     * F3.6, F4.1, RG22 à RG24 : confirmation atomique. Annule les autres acceptations de l'année, libère leurs places,
     * crée une seule convention et clôture l'offre complète. Un nouvel appel renvoie la convention existante.
     */
    @Transactional
    public Confirmation confirm(Actor actor, long applicationId) {
        actor.require(Role.ETUDIANT);
        Application target = owned(actor, applicationId);
        years.lockForMutation(target.getYearId());
        lockStudent(actor.id());
        em.refresh(target);
        if (target.getStatus() == ApplicationStatus.CONFIRMEE) {
            Agreement existing = agreements.findByApplicationId(applicationId).orElseThrow();
            return new Confirmation(existing.getId(), List.of(), true);
        }
        if (target.getStatus() != ApplicationStatus.ACCEPTEE) {
            throw BusinessException.conflict("INVALID_TRANSITION",
                    "Seule une candidature acceptée peut être confirmée (état actuel : " + target.getStatus() + ").");
        }
        List<Application> accepted = applications.findByStudentYearStatus(actor.id(), target.getYearId(),
                ApplicationStatus.ACCEPTEE);
        TreeSet<Long> offerIds = new TreeSet<>();
        offerIds.add(target.getOfferId());
        accepted.forEach(a -> offerIds.add(a.getOfferId()));
        Offer targetOffer = null;
        for (Long id : offerIds) {
            Offer locked = offers.lockById(id).orElseThrow();
            em.refresh(locked);
            if (id.equals(target.getOfferId())) {
                targetOffer = locked;
            }
        }
        Instant now = time.now();
        Long alreadyConfirmed = jdbc.queryForObject("""
                SELECT COUNT(*) FROM application WHERE student_id = ? AND year_id = ? AND offer_type = ?
                AND status = 'CONFIRMEE'""", Long.class, actor.id(), target.getYearId(), target.getOfferType());
        if (alreadyConfirmed != null && alreadyConfirmed > 0) {
            throw BusinessException.conflict("TYPE_ALREADY_CONFIRMED",
                    "Vous avez déjà confirmé un stage de ce type pour cette année universitaire.");
        }
        target.confirm(now);
        List<Long> cancelled = new ArrayList<>();
        for (Application other : accepted) {
            if (other.getId().equals(target.getId()) || other.getStatus() != ApplicationStatus.ACCEPTEE) {
                continue;
            }
            if (other.isExpiredAt(now)) {
                // D03 : une acceptation déjà échue expire ; elle n'est pas « annulée par un autre choix ».
                expireOne(other, now);
                continue;
            }
            other.cancel(now);
            cancelled.add(other.getId());
            Offer otherOffer = offers.findById(other.getOfferId()).orElseThrow();
            notifications.notifyAll(offerService.managersOf(otherOffer.getCompanyId()),
                    "application:" + other.getId() + ":cancelled", "Acceptation annulée",
                    actor.name() + " a confirmé un autre stage : la place de « " + otherOffer.getTitle()
                            + " » est libérée.", "/entreprise/offres/" + otherOffer.getId());
            audit.record(actor, "CANDIDATURE_ANNULEE", "CANDIDATURE", other.getId(), other.getYearId(),
                    programOf(other), "Confirmation d'une autre offre", otherOffer.getTitle());
        }
        try {
            applications.flush();
        } catch (DataIntegrityViolationException e) {
            throw BusinessException.conflict("TYPE_ALREADY_CONFIRMED",
                    "Vous avez déjà confirmé un stage de ce type pour cette année universitaire.");
        }
        Enrollment enrollment = enrollments.findById(target.getEnrollmentId()).orElseThrow();
        Agreement agreement = agreements.saveAndFlush(new Agreement(target.getId(), actor.id(),
                targetOffer.getCompanyId(), target.getYearId(), enrollment.getProgramId(), target.getOfferType(),
                targetOffer.getStartDate(), targetOffer.getEndDate(), targetOffer.getTitle(), now));
        offerService.closeIfFull(targetOffer);
        audit.record(actor, "CANDIDATURE_CONFIRMEE", "CANDIDATURE", applicationId, target.getYearId(),
                enrollment.getProgramId(), null, targetOffer.getTitle());
        audit.record(actor, "CONVENTION_CREEE", "CONVENTION", agreement.getId(), target.getYearId(),
                enrollment.getProgramId(), null, "Création automatique (F4.1)");
        notifications.notify(actor.id(), "application:" + applicationId + ":confirmed", "Stage confirmé",
                "Votre choix « " + targetOffer.getTitle() + " » est confirmé. La convention est en préparation par "
                        + "l'entreprise.", "/dossiers/" + agreement.getId());
        notifications.notifyAll(offerService.managersOf(targetOffer.getCompanyId()),
                "agreement:" + agreement.getId() + ":created", "Convention à compléter",
                actor.name() + " a confirmé « " + targetOffer.getTitle() + " ». Complétez la convention : tuteur, "
                        + "sujet, missions et gratification.", "/entreprise/conventions/" + agreement.getId());
        return new Confirmation(agreement.getId(), cancelled, false);
    }

    /** RG22 : expiration des acceptations non confirmées dans le délai (tâche planifiée). */
    @Transactional
    public int expireOverdue() {
        int expired = 0;
        Instant now = time.now();
        for (Long id : applications.findExpiredAcceptances(now)) {
            Application a = applications.findById(id).orElse(null);
            if (a == null || years.get(a.getYearId()).archived()) {
                continue;
            }
            years.lockForMutation(a.getYearId());
            lockStudent(a.getStudentId());
            offers.lockById(a.getOfferId());
            em.refresh(a);
            if (!a.isExpiredAt(now)) {
                continue;
            }
            expireOne(a, now);
            expired++;
        }
        return expired;
    }

    /** RG22 : effet unique d'une expiration, que la tâche ou une confirmation la constate. */
    private void expireOne(Application a, Instant now) {
        a.expire(now);
        long id = a.getId();
        Offer offer = offers.findById(a.getOfferId()).orElseThrow();
        audit.record(Actor.system(), "CANDIDATURE_EXPIREE", "CANDIDATURE", id, a.getYearId(), programOf(a),
                "Délai de confirmation dépassé (RG22)", offer.getTitle());
        notifications.notify(a.getStudentId(), "application:" + id + ":expired", "Acceptation expirée",
                "Le délai de confirmation de « " + offer.getTitle() + " » est dépassé.", "/etudiant/candidatures");
        notifications.notifyAll(offerService.managersOf(offer.getCompanyId()), "application:" + id + ":expired",
                "Acceptation expirée", "Une acceptation pour « " + offer.getTitle()
                        + " » a expiré : la place est libérée.", "/entreprise/offres/" + offer.getId());
    }

    private Application owned(Actor actor, long applicationId) {
        Application a = applications.findById(applicationId)
                .orElseThrow(() -> BusinessException.notFound("Candidature"));
        if (!a.getStudentId().equals(actor.id())) {
            throw BusinessException.notFound("Candidature");
        }
        return a;
    }

    private Long programOf(Application a) {
        return enrollments.findById(a.getEnrollmentId()).map(Enrollment::getProgramId).orElse(null);
    }

    private long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }

        private void notifyStudent(Context c, String event, String title, String body) {
        notifications.notify(c.application().getStudentId(), "application:" + c.application().getId() + ":" + event,
                title, body, "/etudiant/candidatures");
    }
}
