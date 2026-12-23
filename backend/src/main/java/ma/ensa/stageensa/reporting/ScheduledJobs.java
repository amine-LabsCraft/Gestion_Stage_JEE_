package ma.ensa.stageensa.reporting;

import ma.ensa.stageensa.agreements.AgreementService;
import ma.ensa.stageensa.applications.ApplicationService;
import ma.ensa.stageensa.internships.InternshipService;
import ma.ensa.stageensa.offers.OfferService;
import ma.ensa.stageensa.shared.notify.MailDispatcher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Tâches planifiées : clôture des offres (RG13), expiration des acceptations (RG22), alerte de signature (RG28),
 * relance des rapports (RG33) et envoi des courriels. Chaque tâche ignore les années archivées et reste
 * idempotente (clés d'événement uniques). Désactivées dans le profil de test.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "stageensa.jobs", name = "enabled", havingValue = "true")
public class ScheduledJobs {

    private static final Logger log = LoggerFactory.getLogger(ScheduledJobs.class);

    private final OfferService offers;
    private final ApplicationService applications;
    private final AgreementService agreements;
    private final InternshipService internships;
    private final MailDispatcher mail;

    public ScheduledJobs(OfferService offers, ApplicationService applications, AgreementService agreements,
                         InternshipService internships, MailDispatcher mail) {
        this.offers = offers;
        this.applications = applications;
        this.agreements = agreements;
        this.internships = internships;
        this.mail = mail;
    }

    @Scheduled(cron = "${stageensa.jobs.business-cron}", zone = "${stageensa.zone-id}")
    public void business() {
        if (ma.ensa.stageensa.shared.time.SeedLock.active()) {
            return;
        }
        run("clôture des offres", offers::closeExpired);
        run("expiration des acceptations", applications::expireOverdue);
        run("alertes de signature", agreements::signatureAlerts);
        run("relances de rapport", internships::lateReportReminders);
    }

    @Scheduled(fixedDelayString = "${stageensa.jobs.mail-delay-ms}", initialDelay = 5000)
    public void mails() {
        if (ma.ensa.stageensa.shared.time.SeedLock.active()) {
            return;
        }
        try {
            var r = mail.dispatchDue();
            if (r.sent() + r.failed() > 0) {
                log.info("Courriels : {} envoyés, {} en échec", r.sent(), r.failed());
            }
        } catch (RuntimeException e) {
            log.warn("Envoi des courriels interrompu : {}", e.getClass().getSimpleName());
        }
    }

    private void run(String name, java.util.function.IntSupplier job) {
        try {
            int n = job.getAsInt();
            if (n > 0) {
                log.info("Tâche {} : {} élément(s) traité(s)", name, n);
            }
        } catch (RuntimeException e) {
            log.warn("Tâche {} en échec : {}", name, e.getMessage());
        }
    }
}
