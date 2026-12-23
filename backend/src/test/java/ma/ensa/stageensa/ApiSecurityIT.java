package ma.ensa.stageensa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import ma.ensa.stageensa.accounts.AccountDtos;
import ma.ensa.stageensa.shared.security.AccountPrincipal;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Couche HTTP : session, CSRF, 401/403/404, isolation par filière et par entreprise (RG6), fichiers et exports. */
@AutoConfigureMockMvc
class ApiSecurityIT extends IntegrationTest {

    @Autowired MockMvc mvc;

    private static RequestPostProcessor as(Actor a) {
        return user(new AccountPrincipal(a.id(), a.email(), a.role(), a.name(), true, "$2a$10$x"));
    }

    @Test
    void assistantExigeSessionCsrfEtCoordinationPourIndexer() throws Exception {
        Actor learner = student("GI", 3);
        mvc.perform(get("/api/health")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/ingest").with(as(learner)).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/api/chat").with(as(learner)).contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isForbidden());
        for (String path : java.util.List.of("/api/chat", "/api/chat/stream")) {
            for (String question : java.util.List.of(" ", "a".repeat(501))) {
                mvc.perform(post(path).with(as(learner)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"" + question + "\"}")).andExpect(status().isBadRequest());
            }
        }
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options("/api/chat")
                        .header("Origin", "https://autre.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void documentationSwaggerAccessibleSansSessionSansOuvrirLApi() throws Exception {
        mvc.perform(get("/api/v1/docs"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("/api/v1/swagger-ui/index.html")));
        mvc.perform(get("/api/v1/swagger-ui/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsStringIgnoringCase("swagger")));
        mvc.perform(get("/api/v1/openapi")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/session/login']").exists());
        // L'ouverture se limite à la lecture des ressources de Swagger UI : le reste de l'API reste protégé.
        mvc.perform(post("/api/v1/swagger-ui/index.html").with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/me/dashboard")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/coordination/dashboard")).andExpect(status().isUnauthorized());
    }

    /** csrf() de Spring remplace le dépôt de jetons du contexte partagé : ce test, qui lit le vrai cookie, part d'un contexte neuf. */
    @Test
    @DirtiesContext(methodMode = DirtiesContext.MethodMode.BEFORE_METHOD)
    void connexionAvecCsrfPuisRevocationImmediate() throws Exception {
        Actor student = student("GI", 3);
        MvcResult csrfRes = mvc.perform(get("/api/v1/session/csrf")).andExpect(status().isOk()).andReturn();
        Cookie xsrf = csrfRes.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrf).isNotNull();
        String body = "{\"email\":\"" + student.email().toUpperCase() + "\",\"password\":\"" + PASSWORD + "\"}";

        mvc.perform(post("/api/v1/session/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        mvc.perform(post("/api/v1/session/login").cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON).content(body.replace(PASSWORD, "mauvais-mot")))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("BAD_CREDENTIALS"));
        MvcResult login = mvc.perform(post("/api/v1/session/login").cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ETUDIANT")).andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
        assertThat(session).isNotNull();
        mvc.perform(get("/api/v1/me/dashboard").session(session)).andExpect(status().isOk());

        // F1.5 : désactivation par le coordinateur, effet à la requête suivante.
        mvc.perform(post("/api/v1/coordination/accounts/" + student.id() + "/activation").with(as(coordinator)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false,\"reason\":\"Test\"}"))
                .andExpect(status().is2xxSuccessful());
        mvc.perform(get("/api/v1/me/dashboard").session(session))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));
    }

    @Test
    void codesHttpSelonSessionEtRole() throws Exception {
        Actor student = student("GI", 3);
        mvc.perform(get("/api/v1/agreements")).andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
        mvc.perform(get("/api/v1/coordination/dashboard").with(as(student))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/company/offers").with(as(student))).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/coordination/years").with(as(student)).with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    void isolementParFiliereEtParEntreprise() throws Exception {
        Actor manager = company("Casablanca", "Banque");
        Actor tutor = tutor(manager);
        Actor otherManager = company("Rabat", "Banque");
        Actor supervisor = teacher();
        Actor stranger = teacher();
        Actor iidStudent = student("IID", 5);
        long offerId = pfeOffer(manager, 3);
        long agreementId = signedAgreement(manager, tutor, iidStudent, supervisor, offerId);
        long cv = jdbc.queryForObject("SELECT a.cv_document_id FROM application a WHERE a.student_id = ?", Long.class,
                iidStudent.id());
        long appId = jdbc.queryForObject("SELECT id FROM application WHERE student_id = ?", Long.class, iidStudent.id());
        Actor giCoordinator = coordinatorOf("GI");
        Actor otherStudent = student("IID", 5);
        long iid = programId("IID");

        // Coordinateur d'une autre filière : dossier, document, tableau de bord, export introuvables (404).
        mvc.perform(get("/api/v1/agreements/" + agreementId).with(as(giCoordinator))).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/documents/" + cv).with(as(giCoordinator))).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/coordination/dashboard?programId=" + iid).with(as(giCoordinator)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/coordination/exports/agreements?programId=" + iid).with(as(giCoordinator)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/agreements").with(as(giCoordinator))).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/agreements").with(as(coordinator))).andExpect(jsonPath("$.length()").value(1));

        // Autre entreprise, autre étudiant, enseignant non affecté : 404.
        mvc.perform(get("/api/v1/applications/" + appId).with(as(otherManager))).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/documents/" + cv).with(as(otherManager))).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/agreements/" + agreementId).with(as(otherStudent))).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/agreements/" + agreementId).with(as(stranger))).andExpect(status().isNotFound());

        // Parties du dossier : lecture autorisée, mais action réservée selon le rôle contextuel (403).
        mvc.perform(get("/api/v1/agreements/" + agreementId).with(as(supervisor))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/documents/" + cv).with(as(manager))).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"));
        mvc.perform(post("/api/v1/agreements/" + agreementId + "/cancel").with(as(tutor)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"approve\":false,\"reason\":\"x\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/agreements/" + agreementId).with(as(tutor))).andExpect(status().isOk())
                .andExpect(jsonPath("$.relations[0]").value("TUTOR"));
    }

    @Test
    void depotsPdfControles() throws Exception {
        Actor student = student("GE", 2);
        MockMultipartFile fake = new MockMultipartFile("file", "cv.pdf", "application/pdf",
                "pas un pdf".getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/v1/me/cv").file(fake).with(as(student)).with(csrf()))
                .andExpect(status().isUnsupportedMediaType()).andExpect(jsonPath("$.code").value("PDF_REQUIRED"));
        byte[] big = new byte[11 * 1024 * 1024];
        byte[] head = "%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(head, 0, big, 0, head.length);
        mvc.perform(multipart("/api/v1/me/cv").file(new MockMultipartFile("file", "cv.pdf", "application/pdf", big))
                        .with(as(student)).with(csrf()))
                .andExpect(status().isPayloadTooLarge()).andExpect(jsonPath("$.code").value("DOCUMENT_TOO_LARGE"));
        mvc.perform(multipart("/api/v1/me/cv").file(pdfFile("file", "CV")).with(as(student)).with(csrf()))
                .andExpect(status().is2xxSuccessful());
    }

    @Test
    void exportCsvNeutraliseLesFormules() throws Exception {
        accounts.registerStudent(new AccountDtos.StudentRegistration("=HYPERLINK(\"http://x\")", "formule@etu.stageensa.example",
                PASSWORD, "F" + String.format("%07d", seq()), "RST", 1));
        MvcResult r = mvc.perform(get("/api/v1/coordination/exports/students-without-internship").with(as(coordinator)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("attachment")))
                .andReturn();
        String csv = new String(r.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(csv).startsWith("﻿").contains("\"'=HYPERLINK(\"\"http://x\"\")\"").doesNotContain(";=HYPERLINK");
        mvc.perform(get("/api/v1/coordination/exports/inconnu").with(as(coordinator))).andExpect(status().isNotFound());
    }
}
