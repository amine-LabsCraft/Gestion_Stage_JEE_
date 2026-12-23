package ma.ensa.stageensa;

import static ma.ensa.stageensa.accounts.TokenService.Purpose.INVITATION;
import static ma.ensa.stageensa.accounts.TokenService.Purpose.RESET;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import ma.ensa.stageensa.accounts.AccountDtos;
import ma.ensa.stageensa.accounts.PasswordService;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.notify.MailDispatcher;
import ma.ensa.stageensa.shared.security.AccountPrincipal;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@AutoConfigureMockMvc(print = org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint.NONE)
class PasswordLifecycleIT extends IntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired PasswordService passwords;
    @Autowired ma.ensa.stageensa.accounts.ProfileService profiles;
    @Autowired MailDispatcher mail;
    @Autowired org.springframework.transaction.support.TransactionTemplate transaction;

    @Test
    void profilEtChangementConcurrentsNeRetablissentPasLeSecretInitial() throws Exception {
        var actor = student("GI", 3);
        var principal = new AccountPrincipal(actor.id(), actor.email(), actor.role(), actor.name(), true, null);
        var renamed = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        String next = fixtureSecret();
        try (var pool = Executors.newFixedThreadPool(2)) {
            var edit = pool.submit(() -> transaction.executeWithoutResult(tx -> {
                profiles.update(actor, new AccountDtos.ProfileUpdate(
                        "Profil mis à jour", null, null, null, null, null, null));
                renamed.countDown();
                try {
                    if (!release.await(10, TimeUnit.SECONDS)) throw new AssertionError("Renommage bloqué");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(e);
                }
            }));
            assertThat(renamed.await(8, TimeUnit.SECONDS)).isTrue();
            var change = pool.submit(() -> passwords.change(principal, PASSWORD, next));
            try {
                change.get(2, TimeUnit.SECONDS);
            } catch (java.util.concurrent.TimeoutException expected) {
                // Le compte reste verrouillé jusqu'à la validation du renommage.
            } finally {
                release.countDown();
            }
            edit.get(8, TimeUnit.SECONDS);
            change.get(8, TimeUnit.SECONDS);
        }
        String hash = jdbc.queryForObject("SELECT password_hash FROM account WHERE id = ?", String.class, actor.id());
        assertThat(encoder.matches(PASSWORD, hash)).isFalse();
        assertThat(encoder.matches(next, hash)).isTrue();
        assertThat(login(actor.email(), next)).isNotNull();
    }

    @Test
    void nomReluApresRenommageDansLaMemeSession() {
        var actor = student("GI", 3);
        var principal = new AccountPrincipal(actor.id(), actor.email(), actor.role(), actor.name(), true, null);
        String newName = "Profil " + seq() + " de démonstration";
        profiles.update(actor, new AccountDtos.ProfileUpdate(newName, null, null, null, null, null, null));
        assertThatThrownBy(() -> passwords.change(principal, PASSWORD, newName))
                .isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.code()).isEqualTo("PASSWORD_PERSONAL"));
        String raw = tokens.issue(actor.id(), RESET);
        assertThatThrownBy(() -> passwords.set(raw, newName))
                .isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.code()).isEqualTo("PASSWORD_PERSONAL"));
    }

    private static final String ROOT = "/api/v1/session/password/";
    private static final String MAIL = System.getenv().getOrDefault("STAGEENSA_MAILPIT_API", "http://127.0.0.1:8025");
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    private long invite(Actor creator) {
        return accounts.createTeacher(creator, new AccountDtos.TeacherCreation(
                "Enseignant fictif", "invite" + seq() + "@ens.stageensa.example", "Tests"));
    }

    private RequestPostProcessor as(Actor actor) {
        return user(new AccountPrincipal(actor.id(), actor.email(), actor.role(), actor.name(), true, null));
    }

    private ResultActions request(String action, Map<String, String> fields) throws Exception {
        return mvc.perform(post(ROOT + action).with(csrf()).contentType("application/json")
                .content(json.writeValueAsBytes(fields)));
    }

    private MockHttpSession login(String email, String password) throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/v1/session/login").with(csrf()).contentType("application/json")
                .content(json.writeValueAsBytes(Map.of("email", email, "password", password))))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
    }

    private void expired(String raw) throws Exception {
        request("check", Map.of("token", raw)).andExpect(status().isGone()).andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
        request("set", Map.of("token", raw, "newPassword", fixtureSecret()))
                .andExpect(status().isGone()).andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
    }

    private JsonNode read(String path) throws Exception {
        var response = client.send(HttpRequest.newBuilder(URI.create(MAIL + "/api/v1/" + path))
                .timeout(Duration.ofSeconds(5)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        return json.readTree(response.body());
    }

    private String readLink(long id) throws Exception {
        String email = jdbc.queryForObject("SELECT email FROM account WHERE id = ?", String.class, id);
        mail.dispatchDue();
        String query = "search?query=" + URLEncoder.encode("to:" + email, StandardCharsets.UTF_8);
        String messageId = await().atMost(Duration.ofSeconds(10)).until(
                () -> read(query).path("messages").path(0).path("ID").asText(), s -> !s.isEmpty());
        var matcher = Pattern.compile("/mot-de-passe#jeton=([A-Za-z0-9_-]{43})")
                .matcher(read("message/" + messageId).path("Text").asText());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    @Test
    void invitationPermetDeDefinirLeMotDePasseUneSeuleFois() throws Exception {
        long id = invite(coordinator);
        String raw = readLink(id);
        request("check", Map.of("token", raw)).andExpect(status().isOk())
                .andExpect(jsonPath("$.purpose").value("INVITATION"))
                .andExpect(jsonPath("$.maskedEmail").value("i***@ens.stageensa.example"));
        request("set", Map.of("token", raw, "newPassword", fixtureSecret().substring(0, 8)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("PASSWORD_TOO_SHORT"));
        String next = fixtureSecret();
        request("set", Map.of("token", raw, "newPassword", next)).andExpect(status().isNoContent());
        expired(raw);
        String email = jdbc.queryForObject("SELECT email FROM account WHERE id = ?", String.class, id);
        assertThat(login(email, next)).isNotNull();
        assertThat(jdbc.queryForObject("SELECT credentials_version FROM account WHERE id = ? AND password_changed_at IS NOT NULL",
                Integer.class, id)).isOne();
        mvc.perform(post("/api/v1/coordination/teachers/{id}/invitation", id).with(as(coordinator)).with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    void jetonExpireRefuseAvecHorlogeAvancee() throws Exception {
        long id = invite(coordinator);
        String raw = tokens.issue(id, INVITATION);
        clock.advance(Duration.ofHours(72));
        expired(raw);
        String reset = tokens.issue(id, RESET);
        clock.advance(Duration.ofMinutes(60));
        expired(reset);
        long other = invite(coordinator);
        clock.advance(Duration.ofHours(73));
        mail.dispatchDue();
        erased(other);
    }

    @Test
    void jetonReutiliseRefuse() throws Exception {
        long id = invite(coordinator);
        String raw = tokens.issue(id, RESET);
        tokens.consume(raw, RESET);
        expired(raw);
    }

    @Test
    void jetonForgeOuInconnuRefuseAvecLeMemeCode() throws Exception {
        expired(fixtureSecret());
        expired(fixtureSecret().substring(0, 20));
    }

    @Test
    void deuxConsommationsSimultaneesUneSeuleReussit() throws Exception {
        long id = invite(coordinator);
        String raw = tokens.issue(id, RESET);
        var barrier = new CyclicBarrier(2);
        Callable<String> attempt = () -> {
            barrier.await(10, TimeUnit.SECONDS);
            try {
                tokens.consume(raw, RESET);
                return "OK";
            } catch (BusinessException e) {
                return e.code();
            }
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(attempt);
            var b = pool.submit(attempt);
            assertThat(java.util.List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder("OK", "TOKEN_INVALID");
        }
    }

    private int resets(long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM account_token WHERE account_id = ? AND purpose = 'RESET'",
                Integer.class, id);
    }

    @Test
    void motDePasseOublieMemeReponsePourAdresseInconnueOuDesactivee() throws Exception {
        Actor active = student("GI", 3);
        Actor disabled = student("GI", 3);
        accounts.setActive(coordinator, disabled.id(), false, "Recette");
        for (String email : new String[]{"inconnu@stageensa.example", disabled.email(), active.email()}) {
            var res = request("forgot", Map.of("email", email)).andExpect(status().isAccepted()).andReturn();
            assertThat(res.getResponse().getContentAsByteArray()).isEmpty();
        }
        await().atMost(Duration.ofSeconds(8)).until(() -> resets(active.id()) == 1);
        for (int i = 0; i < 4; i++) {
            passwords.forgot(active.email());
        }
        assertThat(resets(active.id())).isEqualTo(3);
        assertThat(resets(disabled.id())).isZero();
        String reset = readLink(active.id());
        String next = fixtureSecret();
        request("set", Map.of("token", reset, "newPassword", next)).andExpect(status().isNoContent());
        assertThat(login(active.email(), next)).isNotNull();
        expired(reset);
        clock.advance(Duration.ofHours(1));
        passwords.forgot(active.email());
        assertThat(resets(active.id())).isEqualTo(4);
    }

    @Test
    void changementInvalideLesAutresSessions() throws Exception {
        Actor actor = student("GI", 3);
        var primary = login(actor.email(), PASSWORD);
        var other = login(actor.email(), PASSWORD);
        String oldId = primary.getId();
        String raw = tokens.issue(actor.id(), RESET);
        String next = fixtureSecret();
        mvc.perform(put("/api/v1/me/password").with(csrf()).session(primary).contentType("application/json")
                        .content(json.writeValueAsBytes(Map.of("currentPassword", PASSWORD, "newPassword", next))))
                .andExpect(status().isNoContent());
        assertThat(java.security.MessageDigest.isEqual(primary.getId().getBytes(StandardCharsets.UTF_8),
                oldId.getBytes(StandardCharsets.UTF_8))).isFalse();
        mvc.perform(get("/api/v1/me/dashboard").session(primary)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/me/dashboard").session(other)).andExpect(status().isUnauthorized());
        expired(raw);
        assertThat(login(actor.email(), next)).isNotNull();
    }

    @Test
    void changementExigeLAncienMotDePasse() throws Exception {
        Actor actor = student("GI", 3);
        mvc.perform(put("/api/v1/me/password").with(csrf()).with(as(actor)).contentType("application/json")
                        .content(json.writeValueAsBytes(Map.of("currentPassword", fixtureSecret(), "newPassword", fixtureSecret()))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("CURRENT_PASSWORD_INVALID"));
        assertThat(login(actor.email(), PASSWORD)).isNotNull();
    }

    @Test
    void jetonJamaisStockeEnClair() throws Exception {
        long id = invite(coordinator);
        String body = jdbc.queryForObject("""
                SELECT m.body FROM mail_outbox m JOIN account_token t ON m.account_token_id = t.id
                WHERE t.account_id = ?""", String.class, id);
        assertThat(body.contains("#jeton=")).isFalse();
        String raw = readLink(id);
        assertThat(body.contains(raw)).isFalse();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM account_token WHERE account_id = ? AND token_hash = SHA2(?,256)",
                Integer.class, id, raw)).isOne();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE LOCATE(?, CONCAT_WS('',details,reason)) > 0",
                Integer.class, raw)).isZero();
    }

    private void erased(long id) {
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM mail_outbox m JOIN account_token t ON m.account_token_id = t.id
                WHERE t.account_id = ? AND m.`sensitive` = 1 AND m.body = '[contenu sensible effacé]'""",
                Integer.class, id)).isOne();
    }

    @Test
    void courrielSensibleEfaceApresEnvoi() throws Exception {
        long id = invite(coordinator);
        String raw = readLink(id);
        assertThat(passwords.check(raw).purpose()).isEqualTo(INVITATION);
        erased(id);
    }

    @Test
    void renvoiInvitationHorsPerimetreRefuse() throws Exception {
        Actor creator = coordinatorOf("GI");
        Actor outsider = coordinatorOf("IID");
        Actor bridge = coordinatorOf("GI", "IID");
        long id = invite(creator);
        String initial = readLink(id);
        String teacher = "/api/v1/coordination/teachers/{id}/invitation";
        mvc.perform(post(teacher, id).with(as(bridge)).with(csrf())).andExpect(status().isNoContent());
        expired(initial);
        mvc.perform(post(teacher, id).with(as(outsider)).with(csrf())).andExpect(status().isNotFound());
        Actor manager = company("Ville A", "Service");
        Actor stranger = company("Ville B", "Service");
        long tutorId = accounts.addTutor(manager, new AccountDtos.TutorCreation("Tuteur fictif",
                "invite" + seq() + "@societe.stageensa.example", "Suivi"));
        String tutor = "/api/v1/company/members/{id}/invitation";
        mvc.perform(post(tutor, tutorId).with(as(stranger)).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post(tutor, tutorId).with(as(manager)).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(post(teacher, id).with(as(manager)).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post(tutor, tutorId).with(as(creator)).with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    void desactivationRevoqueMemeApresReactivation() throws Exception {
        long id = invite(coordinator);
        String raw = readLink(id);
        accounts.setActive(coordinator, id, false, "Recette");
        accounts.setActive(coordinator, id, true, "Recette");
        expired(raw);
    }

    @Test
    void csrfEtSessionObligatoires() throws Exception {
        for (String action : new String[]{"check", "forgot", "set"}) {
            mvc.perform(post(ROOT + action).contentType("application/json").content("{}"))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(put("/api/v1/me/password").with(csrf()).contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
        assertThatThrownBy(() -> tokens.issue(-1, RESET)).isInstanceOf(BusinessException.class);
    }
}
