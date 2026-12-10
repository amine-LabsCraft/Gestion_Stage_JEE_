package ma.ensa.stageensa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import ma.ensa.stageensa.reporting.ReportingQueries;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Régressions du tableau de bord étudiant (RG17, RG22) et du pilotage (F7.3, F7.4) : une même définition pour le quota
 * appliqué, le chiffre affiché et l'export ; des graphiques alignés sur l'indicateur des offres publiées.
 */
class DossierPilotageIT extends IntegrationTest {

    @Autowired ReportingQueries reporting;

    @Test
    void quotaDistinctDesPropositionsAConfirmer() {
        Actor manager = company("Oujda", "Informatique");
        Actor s = student("IID", 5);
        long accepted1 = acceptedApplication(manager, s, pfeOffer(manager, 1));
        long accepted2 = acceptedApplication(manager, s, pfeOffer(manager, 1));
        apply(s, pfeOffer(manager, 1));
        long interview = apply(s, pfeOffer(manager, 1));
        applications.review(manager, interview);
        applications.scheduleInterview(manager, interview, clock.instant().plus(Duration.ofDays(3)), "Salle fictive", null);

        var d = reporting.student(s);
        assertThat(d.activeApplications()).as("RG17 : SOUMISE, EN_EXAMEN, ENTRETIEN seulement").isEqualTo(2);
        assertThat(d.maxActiveApplications()).isEqualTo(5);
        assertThat(d.proposals()).extracting(ReportingQueries.Proposal::applicationId)
                .containsExactlyInAnyOrder(accepted1, accepted2);
        assertThat(d.proposals()).allSatisfy(p -> assertThat(p.expiresAt()).isAfter(clock.instant()));
        assertThat(d.confirmationDays()).isEqualTo(7);
        assertThat(d.deadlines()).filteredOn(x -> x.kind().equals("CONFIRMATION")).hasSize(2);

        // Les acceptations ne consomment pas le quota : trois candidatures de plus atteignent la limite de cinq.
        for (int i = 0; i < 3; i++) {
            apply(s, pfeOffer(manager, 1));
        }
        assertThat(reporting.student(s).activeApplications()).isEqualTo(5);
        long sixth = pfeOffer(manager, 1);
        assertThatThrownBy(() -> apply(s, sixth)).hasFieldOrPropertyWithValue("code", "TOO_MANY_ACTIVE_APPLICATIONS");

        // F7.4 : la colonne « Candidatures actives » de l'export suit la même définition.
        String csv = new String(reporting.export(coordinator, "students-without-internship", null, programId("IID"))
                .content(), StandardCharsets.UTF_8);
        String line = Arrays.stream(csv.split("\r\n")).filter(l -> l.contains(s.email())).findFirst().orElseThrow();
        assertThat(line.split(";")[5]).isEqualTo("5");

        // RG22 : une proposition échue n'est plus proposée, même avant le passage de la tâche d'expiration.
        clock.advance(Duration.ofDays(8));
        var later = reporting.student(s);
        assertThat(later.proposals()).isEmpty();
        assertThat(later.deadlines()).noneMatch(x -> x.kind().equals("CONFIRMATION"));
    }

    @Test
    void graphiquesSurLePerimetreDesOffresPubliees() {
        Actor manager = company("Safi", "Chimie");
        pfeOffer(manager, 2);
        pfeOffer(manager, 2);
        long closed = pfeOffer(manager, 2);
        offers.close(manager, closed);

        var dash = reporting.coordinator(coordinator, null, programId("IID"));
        assertThat(dash.offersByStatus()).containsKey("CLOTUREE");
        assertThat(dash.publishedOffers()).isGreaterThanOrEqualTo(2);
        assertThat(dash.sectors().stream().mapToLong(ReportingQueries.Bucket::count).sum())
                .as("secteurs : même périmètre que l'indicateur").isEqualTo(dash.publishedOffers());
        assertThat(dash.cities().stream().mapToLong(ReportingQueries.Bucket::count).sum())
                .as("villes : même périmètre que l'indicateur").isEqualTo(dash.publishedOffers());
        assertThat(dash.sectors()).filteredOn(b -> b.label().equals("Chimie")).extracting(ReportingQueries.Bucket::count)
                .containsExactly(2L);
    }
}
