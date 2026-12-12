package ma.ensa.stageensa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import ma.ensa.stageensa.shared.config.AppProperties;
import ma.ensa.stageensa.shared.notify.MailDispatcher;
import ma.ensa.stageensa.shared.notify.NotificationService;
import ma.ensa.stageensa.shared.time.SchoolTime;
import ma.ensa.stageensa.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * D01 (diagnostic du 12 décembre 2026) : prise en charge atomique et récupérable de la file de courriels (RG44).
 * Les expéditeurs « simulés » sont nommés comme tels ; le dernier test passe par le vrai SMTP Mailpit.
 */
class MailDispatcherIT extends IntegrationTest {

    private static final String MAILPIT_API = System.getenv().getOrDefault("STAGEENSA_MAILPIT_API", "http://127.0.0.1:8025");
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @Autowired NotificationService notifications;
    @Autowired TransactionTemplate tx;
    @Autowired SchoolTime time;
    @Autowired AppProperties properties;
    @Autowired JavaMailSender realSender;

    /** Expéditeur simulé : compte les appels et exécute une action avant de « réussir ». */
    static class SimulatedSender extends JavaMailSenderImpl {
        final AtomicInteger calls = new AtomicInteger();
        final Runnable onSend;

        SimulatedSender(Runnable onSend) {
            this.onSend = onSend;
        }

        @Override public void send(SimpleMailMessage message) {
            calls.incrementAndGet();
            onSend.run();
        }

        @Override public void send(SimpleMailMessage... messages) {
            for (var m : messages) {
                send(m);
            }
        }
    }

    @BeforeEach
    void emptyQueue() {
        jdbc.update("UPDATE mail_outbox SET status = 'ENVOYE' WHERE status = 'EN_ATTENTE'");
    }

    private long queue(String marker) {
        String key = "test:d01:" + marker;
        tx.executeWithoutResult(s -> notifications.notify(coordinator.id(), key, "Essai D01", marker, null));
        return jdbc.queryForObject("SELECT o.id FROM mail_outbox o JOIN notification n ON n.id = o.notification_id "
                + "WHERE n.event_key = ?", Long.class, key);
    }

    private String status(long id) {
        return jdbc.queryForObject("SELECT status FROM mail_outbox WHERE id = ?", String.class, id);
    }

    private int attempts(long id) {
        return jdbc.queryForObject("SELECT attempts FROM mail_outbox WHERE id = ?", Integer.class, id);
    }

    @Test
    void deuxDistributeursUnSeulEnvoi() throws Exception {
        long id = queue("concurrence" + seq());
        var both = new CountDownLatch(2);
        var sender = new SimulatedSender(() -> {
            both.countDown();
            try {
                both.await(2, TimeUnit.SECONDS); // laisse au second distributeur le temps de tenter sa chance
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        var dispatch = new MailDispatcher(jdbc, sender, time, properties);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(dispatch::dispatchDue);
            var second = pool.submit(dispatch::dispatchDue);
            int reported = first.get(10, TimeUnit.SECONDS).sent() + second.get(10, TimeUnit.SECONDS).sent();
            assertThat(sender.calls.get()).as("appels à l'expéditeur simulé").isOne();
            assertThat(reported).isOne();
        }
        assertThat(status(id)).isEqualTo("ENVOYE");
        assertThat(attempts(id)).isOne();
    }

    @Test
    void panneAvantEnvoiPuisReprisApresLeBail() {
        long id = queue("panne" + seq());
        var crashing = new MailDispatcher(jdbc, new SimulatedSender(() -> {
            throw new IllegalStateException("Arrêt simulé du processus avant l'envoi");
        }), time, properties);
        assertThatThrownBy(crashing::dispatchDue).isInstanceOf(IllegalStateException.class);
        assertThat(status(id)).isEqualTo("EN_ATTENTE");
        assertThat(attempts(id)).isOne();

        var healthy = new SimulatedSender(() -> { });
        var dispatch = new MailDispatcher(jdbc, healthy, time, properties);
        assertThat(dispatch.dispatchDue().sent()).as("bail encore actif").isZero();
        clock.advance(Duration.ofMinutes(6));
        assertThat(dispatch.dispatchDue().sent()).isOne();
        assertThat(healthy.calls.get()).isOne();
        assertThat(status(id)).isEqualTo("ENVOYE");
        assertThat(attempts(id)).isEqualTo(2);
    }

    @Test
    void bailExpirePendantUnEnvoiLentAccuseIgnore() throws Exception {
        long id = queue("lent" + seq());
        var inSend = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var slow = new SimulatedSender(() -> {
            inSend.countDown();
            try {
                release.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        var fast = new SimulatedSender(() -> { });
        try (var pool = Executors.newSingleThreadExecutor()) {
            var slowRun = pool.submit(() -> new MailDispatcher(jdbc, slow, time, properties).dispatchDue());
            assertThat(inSend.await(10, TimeUnit.SECONDS)).isTrue();
            clock.advance(Duration.ofMinutes(6)); // le bail expire pendant l'appel SMTP lent
            assertThat(new MailDispatcher(jdbc, fast, time, properties).dispatchDue().sent()).isOne();
            release.countDown();
            assertThat(slowRun.get(10, TimeUnit.SECONDS).sent()).as("accusé de l'ancien détenteur ignoré").isZero();
        }
        // Livraison « au moins une fois » : deux appels SMTP, une seule ligne finalisée par son détenteur.
        assertThat(slow.calls.get() + fast.calls.get()).isEqualTo(2);
        assertThat(status(id)).isEqualTo("ENVOYE");
        assertThat(attempts(id)).isEqualTo(2);
    }

    @Test
    void reprisesBorneesPuisEchecDefinitif() {
        long id = queue("echec" + seq());
        int max = properties.mail().maxAttempts();
        var failing = new MailDispatcher(jdbc, new SimulatedSender(() -> {
            throw new MailSendException("Refus simulé du serveur SMTP");
        }), time, properties);
        for (int i = 1; i <= max; i++) {
            assertThat(failing.dispatchDue().failed()).isOne();
            assertThat(attempts(id)).isEqualTo(i);
            clock.advance(Duration.ofHours(3));
        }
        assertThat(status(id)).isEqualTo("ECHEC");
        assertThat(failing.dispatchDue().failed()).isZero();

        // Arrêt pendant la dernière tentative autorisée : à l'expiration du bail, la ligne passe en échec.
        long crashed = queue("dernier" + seq());
        jdbc.update("UPDATE mail_outbox SET attempts = ? WHERE id = ?", max, crashed);
        var healthy = new SimulatedSender(() -> { });
        assertThat(new MailDispatcher(jdbc, healthy, time, properties).dispatchDue().failed()).isOne();
        assertThat(healthy.calls.get()).isZero();
        assertThat(status(crashed)).isEqualTo("ECHEC");
    }

    @Test
    void deuxDistributeursReelsUnSeulMessageDansMailpit() throws Exception {
        String marker = "mailpitd01" + Long.toHexString(System.nanoTime());
        long id = queue(marker);
        var dispatch = new MailDispatcher(jdbc, realSender, time, properties);
        int reported;
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(dispatch::dispatchDue);
            var second = pool.submit(dispatch::dispatchDue);
            reported = first.get(20, TimeUnit.SECONDS).sent() + second.get(20, TimeUnit.SECONDS).sent();
        }
        assertThat(reported).isOne();
        assertThat(status(id)).isEqualTo("ENVOYE");
        String url = MAILPIT_API + "/api/v1/search?query=" + URLEncoder.encode(marker, StandardCharsets.UTF_8);
        String body = HTTP.send(HttpRequest.newBuilder(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.ofString()).body();
        var m = java.util.regex.Pattern.compile("\"messages_count\"\\s*:\\s*(\\d+)").matcher(body);
        assertThat(m.find()).isTrue();
        assertThat(Long.parseLong(m.group(1))).as("messages réellement capturés par Mailpit").isOne();
    }
}
