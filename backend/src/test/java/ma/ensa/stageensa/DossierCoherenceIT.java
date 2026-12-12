package ma.ensa.stageensa;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ma.ensa.stageensa.agreements.AgreementQueries;
import ma.ensa.stageensa.internships.InternshipService;
import ma.ensa.stageensa.offers.OfferDtos;
import ma.ensa.stageensa.offers.OfferQueries;
import ma.ensa.stageensa.offers.OfferType;
import ma.ensa.stageensa.reporting.ReportingQueries;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Régressions D02, D04 et D05 (diagnostic du 12 décembre 2026) : cohérence entre pilotage, file et dossier. */
class DossierCoherenceIT extends IntegrationTest {

    @Autowired OfferQueries offerQueries;
    @Autowired ReportingQueries reporting;
    @Autowired AgreementQueries agreementQueries;
    @Autowired InternshipService internships;

    private long submitted(Actor manager, String... programs) {
        List<Long> ids = java.util.Arrays.stream(programs).map(this::programId).toList();
        long id = offers.create(manager, new OfferDtos.OfferInput("Offre commune " + seq(), "Mission fictive", null,
                OfferType.PFE, 4, LocalDate.of(2027, 2, 1), LocalDate.of(2026, 12, 15), "Rabat", "Bureau", 1, ids,
                List.of("Java")));
        offers.submit(manager, id);
        return id;
    }

    private long current() {
        return jdbc.queryForObject("SELECT id FROM academic_year WHERE is_current = 1", Long.class);
    }

    private long dashboard(Actor coordinator, Long programId) {
        return reporting.coordinator(coordinator, null, programId).pendingOffers();
    }

    private OfferQueries.PendingPage queue(Actor coordinator, Long programId, int page, int size) {
        return offerQueries.pendingDecisions(coordinator, current(), programId, page, size);
    }

    // ------------------------------------------------------------------ D02

    @Test
    void d02CompteurEtFileMemeDefinition() {
        Actor m = company("Rabat", "Conseil");
        Actor ge = coordinatorOf("GE"), rst = coordinatorOf("RST"), both = coordinatorOf("GE", "RST");
        assertThat(queue(ge, null, 0, 20).total()).as("0 offre").isZero();
        assertThat(dashboard(ge, null)).isZero();

        long offer = submitted(m, "GE", "RST");
        assertThat(dashboard(ge, null)).isOne();
        assertThat(queue(ge, null, 0, 20).total()).isOne();
        // Deux filières du même coordinateur : une seule ligne, deux filières à traiter.
        var line = queue(both, null, 0, 20);
        assertThat(line.total()).isOne();
        assertThat(line.items().getFirst().myPendingPrograms()).containsExactly("GE", "RST");

        // Vote partiel du coordinateur GE : il n'a plus de décision, RST conserve la sienne.
        offers.review(ge, offer, true, null);
        assertThat(dashboard(ge, null)).isZero();
        assertThat(queue(ge, null, 0, 20).total()).isZero();
        assertThat(dashboard(rst, null)).isOne();
        assertThat(queue(rst, null, 0, 20).items()).extracting(OfferQueries.PendingOffer::id).containsExactly(offer);
        assertThat(queue(both, programId("GE"), 0, 20).total()).isZero();
        assertThat(queue(both, programId("RST"), 0, 20).total()).isOne();
        assertThat(dashboard(both, programId("GE"))).isZero();
        assertThat(dashboard(both, programId("RST"))).isOne();
        // Filière hors périmètre : aucune donnée (RG6).
        assertThat(queue(ge, programId("IID"), 0, 20).total()).isZero();
        assertThat(dashboard(ge, null)).as("compteur global par état distinct")
                .isLessThanOrEqualTo(reporting.coordinator(ge, null, null).offersByStatus().getOrDefault("EN_ATTENTE", 0L));

        // Refus motivé par RST, correction puis nouveau tour : GE doit revoter.
        offers.review(rst, offer, false, "Durée à préciser");
        assertThat(queue(rst, null, 0, 20).total()).isZero();
        var input = new OfferDtos.OfferInput("Offre commune corrigée", "Mission précisée", null, OfferType.PFE, 4,
                LocalDate.of(2027, 2, 1), LocalDate.of(2026, 12, 15), "Rabat", "Bureau", 1,
                List.of(programId("GE"), programId("RST")), List.of("Java"));
        offers.update(m, offer, input);
        offers.submit(m, offer);
        assertThat(dashboard(ge, null)).isOne();
        assertThat(queue(ge, null, 0, 20).items().getFirst().round()).isEqualTo(2);
        assertThat(dashboard(rst, null)).isOne();
    }

    @Test
    void d02PaginationServeurTotalEtOrdreStables() {
        Actor m = company("Fès", "Industrie");
        Actor gpee = coordinatorOf("GPEE");
        List<Long> created = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            created.add(submitted(m, "GPEE"));
        }
        var first = queue(gpee, null, 0, 100);
        var second = queue(gpee, null, 1, 100);
        assertThat(first.total()).isEqualTo(101);
        assertThat(second.total()).isEqualTo(101);
        assertThat(first.items()).hasSize(100);
        assertThat(second.items()).hasSize(1);
        List<Long> all = new ArrayList<>(first.items().stream().map(OfferQueries.PendingOffer::id).toList());
        all.addAll(second.items().stream().map(OfferQueries.PendingOffer::id).toList());
        assertThat(all).doesNotHaveDuplicates().containsExactlyElementsOf(created);
        assertThat(dashboard(gpee, null)).isEqualTo(101);
        assertThat(queue(gpee, null, 0, 1).items()).hasSize(1);
        assertThat(offerQueries.pendingDecisions(gpee, current() + 1000, null, 0, 20).total()).as("autre année").isZero();
    }

    // ------------------------------------------------------------------ D04

    private void evaluate(Actor tutor, long agreement, int... values) {
        var scores = new LinkedHashMap<Long, BigDecimal>();
        List<Long> criteria = jdbc.queryForList("SELECT id FROM criterion WHERE active = 1 ORDER BY id", Long.class);
        for (int i = 0; i < criteria.size(); i++) {
            scores.put(criteria.get(i), BigDecimal.valueOf(values[Math.min(i, values.length - 1)]));
        }
        internships.evaluate(tutor, agreement, scores, null);
    }

    private long initiation(Actor m) {
        return publishedOffer(m, OfferType.STAGE_INITIATION, 1, LocalDate.of(2027, 1, 1), 1, LocalDate.of(2026, 12, 15), "IID");
    }

    @Test
    void d04ResultatHorsPfeParLaSeuleNoteDuTuteur() {
        Actor m = company("Rabat", "Conseil"), t = tutor(m);
        Actor good = student("IID", 2), average = student("IID", 2), failed = student("IID", 2);
        long a1 = signedAgreement(m, t, good, teacher(), initiation(m));
        long a2 = signedAgreement(m, t, average, teacher(), initiation(m));
        long a3 = signedAgreement(m, t, failed, teacher(), initiation(m));
        setToday(LocalDate.of(2027, 2, 2));
        evaluate(t, a1, 15);
        evaluate(t, a2, 14, 14, 14, 14, 13); // 13,8 : moyenne non entière, sous le seuil « bien »
        evaluate(t, a3, 10, 10, 10, 10, 9);  // 9,8 : ajourné

        var d = reporting.student(good);
        assertThat(d.finalGrade()).isEqualByComparingTo("15.00");
        assertThat(d.mention()).isEqualTo("BIEN");
        assertThat(d.admitted()).isTrue();
        assertThat(d.defenseId()).isNull();
        assertThat(d.internships().getFirst().resultBasis()).isEqualTo("TUTEUR");
        assertThat(count("SELECT COUNT(*) FROM defense WHERE agreement_id = ?", a1)).isZero();

        var r2 = reporting.student(average);
        assertThat(r2.finalGrade()).isEqualByComparingTo("13.80");
        assertThat(r2.mention()).isEqualTo("ASSEZ_BIEN");
        var r3 = reporting.student(failed);
        assertThat(r3.mention()).isEqualTo("AJOURNE");
        assertThat(r3.admitted()).isFalse();

        // Même résultat côté coordination, sans jury ni PV.
        var detail = agreementQueries.detail(coordinator, a1);
        assertThat(detail.tutorResult().finalGrade()).isEqualByComparingTo("15.00");
        assertThat(detail.tutorResult().mention()).isEqualTo("BIEN");
        assertThat(detail.tutorResult().admitted()).isTrue();
        assertThat(agreementQueries.detail(good, a1).tutorResult()).isEqualTo(detail.tutorResult());
    }

    // ------------------------------------------------------------------ D05

    @Test
    void d05DeuxStagesLaMemeAnneeDeuxDossiersDistincts() {
        Actor m = company("Rabat", "Conseil"), s = student("IID", 5), t = tutor(m), sup = teacher();
        long placedBefore = reporting.coordinator(coordinator, null, programId("IID")).placement().getFirst().placed();
        long first = signedAgreement(m, t, s, sup, initiation(m));
        long second = signedAgreement(m, t, s, sup, pfeOffer(m, 1));

        var d = reporting.student(s);
        assertThat(d.internships()).extracting(ReportingQueries.InternshipSummary::agreementId).containsExactly(first, second);
        assertThat(d.deadlines().stream().filter(x -> x.kind().equals("RAPPORT")).map(ReportingQueries.Deadline::link))
                .containsExactlyInAnyOrder("/dossiers/" + first, "/dossiers/" + second);
        // Action prioritaire : l'échéance la plus proche (le stage d'initiation commence le premier).
        assertThat(d.agreementId()).isEqualTo(first);
        assertThat(d.deadlines().getFirst().link()).isEqualTo("/dossiers/" + first);
        // Les notifications pointent chacune vers leur dossier.
        for (long id : List.of(first, second)) {
            assertThat(count("SELECT COUNT(*) FROM notification WHERE recipient_id = ? AND link = ?", s.id(), "/dossiers/" + id))
                    .isPositive();
        }
        // RG47 : l'étudiant est compté une seule fois.
        long placedAfter = reporting.coordinator(coordinator, null, programId("IID")).placement().getFirst().placed();
        assertThat(placedAfter - placedBefore).isOne();
        Map<String, Object> distinct = jdbc.queryForMap("""
                SELECT COUNT(DISTINCT g.student_id) AS placed FROM agreement g
                WHERE g.status = 'SIGNEE' AND g.program_id = ? AND g.year_id = ?""", programId("IID"), current());
        assertThat(((Number) distinct.get("placed")).longValue()).isEqualTo(placedAfter);
    }
}
