package ma.ensa.stageensa;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import ma.ensa.stageensa.accounts.AccountDtos;
import ma.ensa.stageensa.shared.config.AppProperties;
import ma.ensa.stageensa.shared.notify.MailDispatcher;
import ma.ensa.stageensa.shared.notify.NotificationService;
import ma.ensa.stageensa.shared.time.SchoolTime;
import ma.ensa.stageensa.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F7.1, RG44 : notification interne et courriel pour un même événement, déduplication, échec SMTP puis reprise.
 * L'envoi réel passe par le SMTP de développement Mailpit, consulté par son API HTTP
 * (STAGEENSA_MAILPIT_API, par défaut http://127.0.0.1:8025).
 */
class NotificationMailIT extends IntegrationTest {

    /** API HTTP de Mailpit, configurable pour une recette isolée. */
    private static final String MAILPIT_API = System.getenv().getOrDefault("STAGEENSA_MAILPIT_API", "http://127.0.0.1:8025");

    @Autowired MailDispatcher dispatcher;
    @Autowired NotificationService notifications;
    @Autowired TransactionTemplate tx;
    @Autowired SchoolTime time;
    @Autowired AppProperties properties;

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    private long mailpitCount(String query) throws Exception {
        String url = MAILPIT_API + "/api/v1/search?query=" + URLEncoder.encode(query, StandardCharsets.UTF_8);
        String body = HTTP.send(HttpRequest.newBuilder(URI.create(url)).GET().build(),
                HttpResponse.BodyHandlers.ofString()).body();
        var m = java.util.regex.Pattern.compile("\"messages_count\"\\s*:\\s*(\\d+)").matcher(body);
        return m.find() ? Long.parseLong(m.group(1)) : -1;
    }

    @Test
    void memeEvenementEnInterneEtParCourriel() throws Exception {
        String token = "jeton" + Long.toHexString(System.nanoTime());
        String company = "Entreprise " + token;
        accounts.registerCompany(new AccountDtos.CompanyRegistration(company, "Services", "Khouribga", "Responsable",
                null, "mail" + seq() + "@entreprise.stageensa.example", PASSWORD));
        Map<String, Object> n = jdbc.queryForMap("""
                SELECT n.id, n.title, o.status, o.recipient_email FROM notification n JOIN mail_outbox o ON o.notification_id = n.id
                WHERE n.recipient_id = ? AND n.body LIKE ?""", coordinator.id(), company + "%");
        assertThat(n.get("status")).isEqualTo("EN_ATTENTE");
        assertThat(n.get("recipient_email")).isEqualTo("coordination@stageensa.example");

        var result = dispatcher.dispatchDue();
        assertThat(result.sent()).isGreaterThanOrEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM mail_outbox WHERE notification_id = ?", String.class, n.get("id")))
                .isEqualTo("ENVOYE");
        assertThat(mailpitCount("to:coordination@stageensa.example " + token)).isEqualTo(1);
    }

    @Test
    void deduplicationParCleDEvenement() {
        String key = "test:dedup:" + seq();
        tx.executeWithoutResult(s -> {
            assertThat(notifications.notify(coordinator.id(), key, "Titre", "Corps", null)).isTrue();
            assertThat(notifications.notify(coordinator.id(), key, "Titre", "Corps", null)).isFalse();
        });
        assertThat(count("SELECT COUNT(*) FROM notification WHERE event_key = ?", key)).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM mail_outbox o JOIN notification n ON n.id = o.notification_id "
                + "WHERE n.event_key = ?", key)).isEqualTo(1);
    }

    @Test
    void echecSmtpSimulePuisReprise() throws Exception {
        String key = "test:retry:" + seq();
        String marker = "reprise" + Long.toHexString(System.nanoTime());
        dispatcher.dispatchDue(); // vide la file des autres tests
        tx.executeWithoutResult(s -> notifications.notify(coordinator.id(), key, "Essai de reprise", marker, null));
        // Simulation nommée : serveur SMTP injoignable (port fermé) pour provoquer l'échec.
        JavaMailSenderImpl unreachable = new JavaMailSenderImpl();
        unreachable.setHost("127.0.0.1");
        unreachable.setPort(1);
        unreachable.getJavaMailProperties().put("mail.smtp.connectiontimeout", "2000");
        MailDispatcher failing = new MailDispatcher(jdbc, unreachable, time, properties);
        assertThat(failing.dispatchDue().failed()).isGreaterThanOrEqualTo(1);
        Map<String, Object> row = jdbc.queryForMap("SELECT o.status, o.attempts, o.last_error FROM mail_outbox o "
                + "JOIN notification n ON n.id = o.notification_id WHERE n.event_key = ?", key);
        assertThat(row.get("status")).isEqualTo("EN_ATTENTE");
        assertThat(((Number) row.get("attempts")).intValue()).isEqualTo(1);
        assertThat((String) row.get("last_error")).doesNotContain("@");
        // Pas de nouvelle tentative avant l'échéance de reprise, puis envoi réel.
        assertThat(dispatcher.dispatchDue().sent()).isZero();
        clock.advance(Duration.ofMinutes(5));
        assertThat(dispatcher.dispatchDue().sent()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT o.status FROM mail_outbox o JOIN notification n ON n.id = o.notification_id "
                + "WHERE n.event_key = ?", String.class, key)).isEqualTo("ENVOYE");
        assertThat(mailpitCount(marker)).isEqualTo(1);
    }
}
