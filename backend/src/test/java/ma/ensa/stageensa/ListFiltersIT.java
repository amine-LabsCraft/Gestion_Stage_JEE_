package ma.ensa.stageensa;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import ma.ensa.stageensa.agreements.AgreementQueries;
import ma.ensa.stageensa.defenses.DefenseQueries;
import ma.ensa.stageensa.offers.OfferType;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Section 5 : listes de conventions et de soutenances filtrées côté serveur (année, filière, recherche), RG6. */
class ListFiltersIT extends IntegrationTest {

    @Autowired AgreementQueries agreementQueries;
    @Autowired DefenseQueries defenseQueries;

    @Test
    void filiereRechercheEtPerimetreCoteServeur() {
        Actor m = company("Rabat", "Conseil"), t = tutor(m);
        Actor iidStudent = student("IID", 5), giStudent = student("GI", 5);
        long iid = signedAgreement(m, t, iidStudent, teacher(), pfeOffer(m, 1));
        long gi = signedAgreement(m, t, giStudent, teacher(),
                publishedOffer(m, OfferType.PFE, 1, LocalDate.of(2027, 2, 1), 4, LocalDate.of(2026, 12, 15), "GI"));
        long year = jdbc.queryForObject("SELECT id FROM academic_year WHERE is_current = 1", Long.class);
        Actor both = coordinatorOf("IID", "GI"), ge = coordinatorOf("GE");

        assertThat(agreementQueries.list(both, year, null, null, null)).extracting(AgreementQueries.AgreementRow::id)
                .containsExactlyInAnyOrder(iid, gi);
        assertThat(agreementQueries.list(both, year, programId("IID"), null, null)).extracting(AgreementQueries.AgreementRow::id)
                .containsExactly(iid);
        assertThat(agreementQueries.list(both, year, programId("GE"), null, null)).as("filière hors périmètre").isEmpty();
        assertThat(agreementQueries.list(ge, year, programId("IID"), null, null)).as("autre coordinateur").isEmpty();
        assertThat(agreementQueries.list(both, year, null, null, giStudent.name())).extracting(AgreementQueries.AgreementRow::id)
                .containsExactly(gi);
        assertThat(agreementQueries.list(both, year, null, "SIGNEE", "%")).as("caractère joker échappé").isEmpty();
        assertThat(agreementQueries.list(both, year + 1000, null, null, null)).as("autre année").isEmpty();
        // L'entreprise ne voit que ses dossiers, même avec un filtre de filière.
        assertThat(agreementQueries.list(m, year, programId("GI"), null, null)).extracting(AgreementQueries.AgreementRow::id)
                .containsExactly(gi);

        assertThat(defenseQueries.list(both, year, null)).extracting(DefenseQueries.DefenseRow::agreementId)
                .containsExactlyInAnyOrder(iid, gi);
        assertThat(defenseQueries.list(both, year, programId("GI"))).extracting(DefenseQueries.DefenseRow::agreementId)
                .containsExactly(gi);
        assertThat(defenseQueries.list(ge, year, programId("GI"))).isEmpty();
    }
}
