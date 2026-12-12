package ma.ensa.stageensa.chat;

import java.util.ArrayList;
import java.util.List;
import ma.ensa.stageensa.agreements.AgreementQueries;
import ma.ensa.stageensa.reporting.ReportingQueries;
import ma.ensa.stageensa.shared.notify.NotificationService;
import ma.ensa.stageensa.shared.security.AccountPrincipal;
import org.springframework.stereotype.Service;

/** Les valeurs viennent de la session courante et ne sont jamais versées dans l’index commun. */
@Service
class ChatContext {
    record Fact(String topic, String source, String value) {}

    private final ReportingQueries reports;
    private final AgreementQueries agreements;
    private final NotificationService notifications;

    ChatContext(ReportingQueries reports, AgreementQueries agreements, NotificationService notifications) {
        this.reports = reports;
        this.agreements = agreements;
        this.notifications = notifications;
    }

    List<Fact> facts(AccountPrincipal user) {
        var facts = new ArrayList<Fact>();
        var actor = user.toActor();
        facts.add(new Fact("Combien de notifications non lues ai-je ?", "Mes notifications",
                "Notifications non lues : " + notifications.unreadCount(user.id()) + "."));
        switch (user.role()) {
            case ETUDIANT -> {
                var dashboard = reports.student(actor);
                String source = "Mon dossier · " + dashboard.yearLabel();
                facts.add(new Fact("Combien de candidatures actives ai-je ?", source,
                        "Candidatures actives : " + dashboard.activeApplications() + " sur "
                                + dashboard.maxActiveApplications() + " autorisées."));
                facts.add(new Fact("Combien de propositions ai-je à confirmer ?", source,
                        "Propositions à confirmer : " + dashboard.proposals().size()
                                + ". Délai de confirmation de l’année : " + dashboard.confirmationDays() + " jours."));
                facts.add(new Fact("Quel est le statut de mes conventions ?", source,
                        dashboard.internships().isEmpty() ? "Aucune convention cette année."
                                : String.join(" · ", dashboard.internships().stream()
                                    .map(stage -> stage.offerType() + " — " + stage.status()).toList())));
            }
            case COORDINATEUR -> {
                var dashboard = reports.coordinator(actor, null, null);
                facts.add(new Fact("Combien d’offres et conventions dois-je valider ?", "Mon pilotage",
                        "Offres à traiter : " + dashboard.pendingOffers() + ". Conventions en attente : "
                                + dashboard.pendingAgreementsCount() + "."));
            }
            case ENTREPRISE, ENSEIGNANT -> facts.add(new Fact("Combien de conventions me concernent ?",
                    "Mes conventions", "Conventions accessibles toutes années confondues : "
                            + agreements.list(actor, null, null).size() + "."));
        }
        return facts;
    }
}
