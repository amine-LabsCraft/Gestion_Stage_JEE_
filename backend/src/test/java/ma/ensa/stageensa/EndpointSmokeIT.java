package ma.ensa.stageensa;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ma.ensa.stageensa.defenses.DefenseService;
import ma.ensa.stageensa.internships.InternshipService;
import ma.ensa.stageensa.shared.security.AccountPrincipal;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.support.IntegrationTest;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Fumée HTTP : chaque route de lecture répond 200 pour le rôle concerné sur un dossier complet (PFE jusqu'au PV),
 * ce qui exerce le SQL des projections et la sérialisation JSON de toutes les réponses.
 */
@AutoConfigureMockMvc
class EndpointSmokeIT extends IntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired InternshipService internships;
    @Autowired DefenseService defenses;

    @Test
    void routesDeLecturePourLesQuatreRoles() throws Exception {
        Actor manager = company("Casablanca", "Informatique");
        Actor tutor = tutor(manager);
        Actor sup = teacher();
        Actor pres = teacher();
        Actor mem = teacher();
        Actor student = student("IID", 5);
        long offer = pfeOffer(manager, 2);
        long g = signedAgreement(manager, tutor, student, sup, offer);
        long app = jdbc.queryForObject("SELECT application_id FROM agreement WHERE id = ?", Long.class, g);
        setToday(LocalDate.of(2027, 2, 20));
        long report = internships.uploadReport(student, g, "Rapport", pdfFile("file", "R"));
        internships.comment(sup, g, report, "Commentaire fictif");
        setToday(LocalDate.of(2027, 6, 2));
        Map<Long, BigDecimal> scores = new LinkedHashMap<>();
        jdbc.queryForList("SELECT id FROM criterion WHERE active = 1", Long.class).forEach(id -> scores.put(id, BigDecimal.TEN));
        internships.evaluate(tutor, g, scores, null);
        internships.uploadFinalReport(student, g, null, pdfFile("file", "Final"));
        long d = defenses.constituteJury(coordinator, g, List.of(sup.id(), pres.id(), mem.id()), pres.id());
        defenses.schedule(coordinator, d, jdbc.queryForObject("SELECT id FROM room WHERE code = 'A101'", Long.class),
                at(LocalDate.of(2027, 6, 20), 9, 0));
        clock.set(at(LocalDate.of(2027, 6, 20), 10, 0));
        for (Actor j : List.of(sup, pres, mem)) {
            defenses.enterGrade(j, d, new BigDecimal("12.5"));
        }
        defenses.validateMinutes(coordinator, d);
        long doc = jdbc.queryForObject("SELECT generated_document_id FROM agreement WHERE id = ?", Long.class, g);
        long year = jdbc.queryForObject("SELECT year_id FROM agreement WHERE id = ?", Long.class, g);
        // Retour à une date où les lectures « courantes » ont du contenu (catalogue ouvert).
        setToday(LocalDate.of(2026, 11, 1));

        Map<Actor, List<String>> routes = new LinkedHashMap<>();
        routes.put(student, List.of("/api/v1/session/me", "/api/v1/registration/programs", "/api/v1/catalog/offers",
                "/api/v1/catalog/offers/" + offer, "/api/v1/me/applications", "/api/v1/applications/" + app,
                "/api/v1/agreements", "/api/v1/agreements/" + g, "/api/v1/defenses", "/api/v1/defenses/" + d,
                "/api/v1/defenses/" + d + "/minutes", "/api/v1/me/dashboard", "/api/v1/notifications",
                "/api/v1/documents/" + doc));
        routes.put(manager, List.of("/api/v1/company/offers", "/api/v1/company/offers/" + offer,
                "/api/v1/company/applications", "/api/v1/company/members", "/api/v1/agreements",
                "/api/v1/agreements/" + g, "/api/v1/notifications"));
        routes.put(tutor, List.of("/api/v1/agreements", "/api/v1/agreements/" + g, "/api/v1/notifications"));
        routes.put(sup, List.of("/api/v1/agreements", "/api/v1/agreements/" + g, "/api/v1/defenses",
                "/api/v1/defenses/" + d, "/api/v1/me/unavailabilities", "/api/v1/rooms", "/api/v1/notifications"));
        routes.put(coordinator, List.of("/api/v1/coordination/accounts", "/api/v1/coordination/teachers",
                "/api/v1/coordination/companies", "/api/v1/coordination/offers/pending", "/api/v1/coordination/offers",
                "/api/v1/coordination/offers/" + offer, "/api/v1/agreements", "/api/v1/agreements/" + g,
                "/api/v1/defenses?yearId=" + year, "/api/v1/defenses/" + d, "/api/v1/defenses/" + d + "/minutes",
                "/api/v1/coordination/dashboard", "/api/v1/coordination/dashboard?yearId=" + year,
                "/api/v1/coordination/audit", "/api/v1/coordination/years",
                "/api/v1/coordination/years/" + year + "/parameters",
                "/api/v1/coordination/exports/students-without-internship", "/api/v1/coordination/exports/agreements",
                "/api/v1/coordination/exports/defenses", "/api/v1/coordination/teachers/load",
                "/api/v1/coordination/occupancy?from=2027-06-01T00:00:00Z&to=2027-07-01T00:00:00Z", "/api/v1/rooms",
                "/api/v1/notifications", "/api/v1/documents/" + doc));

        SoftAssertions soft = new SoftAssertions();
        List<String> failures = new ArrayList<>();
        for (var e : routes.entrySet()) {
            Actor a = e.getKey();
            for (String url : e.getValue()) {
                var res = mvc.perform(get(url).with(user(new AccountPrincipal(a.id(), a.email(), a.role(), a.name(), true,
                        "$2a$10$x")))).andReturn().getResponse();
                if (res.getStatus() != 200) {
                    failures.add(a.role() + " " + url + " → " + res.getStatus() + " " + res.getContentAsString());
                }
            }
        }
        soft.assertThat(failures).isEmpty();
        soft.assertAll();
    }
}
