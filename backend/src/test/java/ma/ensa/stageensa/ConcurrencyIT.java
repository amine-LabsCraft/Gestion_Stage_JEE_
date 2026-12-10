package ma.ensa.stageensa;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import ma.ensa.stageensa.defenses.DefenseService;
import ma.ensa.stageensa.internships.InternshipService;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Invariants simultanés vérifiés sur MySQL avec des transactions réellement concurrentes (un thread et une
 * connexion par requête). On vérifie l'état final en base, pas seulement les exceptions.
 */
class ConcurrencyIT extends IntegrationTest {

    @Autowired DefenseService defenses;
    @Autowired InternshipService internships;
    @Autowired TransactionTemplate tx;

    /** Lance les tâches ensemble et renvoie, pour chacune, "OK" ou le code d'erreur métier. */
    private List<String> race(List<Callable<Object>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();
        for (Callable<Object> t : tasks) {
            futures.add(pool.submit(() -> {
                start.await();
                try {
                    t.call();
                    return "OK";
                } catch (BusinessException e) {
                    return e.code();
                }
            }));
        }
        start.countDown();
        List<String> out = new ArrayList<>();
        for (Future<String> f : futures) {
            out.add(f.get(60, TimeUnit.SECONDS));
        }
        pool.shutdown();
        return out;
    }

    @Test
    void derniereplaceAccepteeUneSeuleFois() throws Exception {
        Actor manager = company("Rabat", "Conseil");
        long offerId = pfeOffer(manager, 1);
        List<Long> apps = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Actor s = student("IID", 5);
            long app = apply(s, offerId);
            applications.review(manager, app);
            applications.scheduleInterview(manager, app, clock.instant().plusSeconds(3600), "Salle fictive", null);
            apps.add(app);
        }
        List<Callable<Object>> tasks = new ArrayList<>();
        apps.forEach(a -> tasks.add(() -> {
            applications.accept(manager, a);
            return null;
        }));
        List<String> results = race(tasks);
        assertThat(results).filteredOn("OK"::equals).hasSize(1);
        assertThat(results).filteredOn("OFFER_FULL"::equals).hasSize(3);
        assertThat(count("SELECT COUNT(*) FROM application WHERE offer_id = ? AND status = 'ACCEPTEE'", offerId))
                .isEqualTo(1);
    }

    @Test
    void confirmationsConcurrentesUneSeuleConvention() throws Exception {
        Actor m1 = company("Rabat", "Conseil");
        Actor m2 = company("Fès", "Industrie");
        Actor student = student("IID", 5);
        long a1 = acceptedApplication(m1, student, pfeOffer(m1, 2));
        long a2 = acceptedApplication(m2, student, pfeOffer(m2, 2));
        List<String> results = race(List.of(
                () -> applications.confirm(student, a1),
                () -> applications.confirm(student, a2),
                () -> applications.confirm(student, a1)));
        assertThat(count("SELECT COUNT(*) FROM application WHERE student_id = ? AND status = 'CONFIRMEE'", student.id()))
                .isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM agreement WHERE student_id = ?", student.id())).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM application WHERE student_id = ? AND status = 'ANNULEE'", student.id()))
                .isEqualTo(1);
        assertThat(results).filteredOn("OK"::equals).hasSizeGreaterThanOrEqualTo(1);
        assertThat(results).allMatch(r -> r.equals("OK") || r.equals("INVALID_TRANSITION"));
    }

    @Test
    void numerotationDesConventionsSansTrouNiDoublon() throws Exception {
        Actor manager = company("Tanger", "Logistique");
        Actor tutor = tutor(manager);
        long offerId = pfeOffer(manager, 10);
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            Actor s = student("IID", 5);
            long g = applications.confirm(s, acceptedApplication(manager, s, offerId)).agreementId();
            agreements.complete(manager, g, tutor.id(), "Sujet fictif", "Missions fictives.", false, null);
            agreements.submit(manager, g);
            ids.add(g);
        }
        List<Callable<Object>> tasks = new ArrayList<>();
        ids.forEach(g -> tasks.add(() -> {
            agreements.decide(coordinator, g, true, null);
            return null;
        }));
        assertThat(race(tasks)).containsOnly("OK");
        List<String> refs = jdbc.queryForList("SELECT reference FROM agreement WHERE status = 'VALIDEE' ORDER BY reference",
                String.class);
        assertThat(refs).hasSize(6).doesNotHaveDuplicates();
        List<Integer> numbers = refs.stream().map(x -> Integer.parseInt(x.substring(10))).toList();
        assertThat(numbers.get(5) - numbers.get(0)).as("numéros consécutifs, sans trou").isEqualTo(5);
        assertThat(count("SELECT MAX(sequence_value) FROM agreement_number")).isEqualTo((long) numbers.get(5));
    }

    @Test
    void planificationConcurrenteSansChevauchement() throws Exception {
        Actor manager = company("Agadir", "Énergie");
        Actor tutor = tutor(manager);
        Actor sup1 = teacher();
        Actor sup2 = teacher();
        Actor p1 = teacher();
        Actor p2 = teacher();
        Actor x1 = teacher();
        Actor x2 = teacher();
        long offerId = pfeOffer(manager, 10);
        Actor s1 = student("IID", 5);
        Actor s2 = student("IID", 5);
        Actor s3 = student("IID", 5);
        long g1 = signedAgreement(manager, tutor, s1, sup1, offerId);
        long g2 = signedAgreement(manager, tutor, s2, sup2, offerId);
        long g3 = signedAgreement(manager, tutor, s3, sup1, offerId);
        setToday(LocalDate.of(2027, 6, 2));
        for (Object[] row : new Object[][] {{s1, g1}, {s2, g2}, {s3, g3}}) {
            internships.uploadFinalReport((Actor) row[0], (Long) row[1], null, pdfFile("file", "Rapport final"));
        }
        long d1 = defenses.constituteJury(coordinator, g1, List.of(sup1.id(), p1.id(), x1.id()), p1.id());
        long d2 = defenses.constituteJury(coordinator, g2, List.of(sup2.id(), p2.id(), x2.id()), p2.id());
        long d3 = defenses.constituteJury(coordinator, g3, List.of(sup1.id(), p2.id(), x2.id()), p2.id());
        long room = jdbc.queryForObject("SELECT id FROM room WHERE code = 'B201'", Long.class);
        long other = jdbc.queryForObject("SELECT id FROM room WHERE code = 'A102'", Long.class);
        Instant ten = at(LocalDate.of(2027, 6, 21), 10, 0);
        Instant tenThirty = at(LocalDate.of(2027, 6, 21), 10, 30);

        // Même salle, débuts différents mais intervalles qui se chevauchent : un seul créneau retenu.
        List<String> r = race(List.of(
                () -> {
                    defenses.schedule(coordinator, d1, room, ten);
                    return null;
                },
                () -> {
                    defenses.schedule(coordinator, d2, room, tenThirty);
                    return null;
                }));
        assertThat(r).containsExactlyInAnyOrder("OK", "DEFENSE_BOOKING_CONFLICT");
        assertThat(count("SELECT COUNT(*) FROM room_booking WHERE room_id = ?", room)).isEqualTo(1);

        // Créneau adjacent (fin exclue, 45 min) : autorisé.
        long scheduled = count("SELECT COUNT(*) FROM room_booking WHERE defense_id = ?", d1) == 1 ? d1 : d2;
        long waiting = scheduled == d1 ? d2 : d1;
        Instant adjacent = (scheduled == d1 ? ten : tenThirty).plusSeconds(45 * 60);
        defenses.schedule(coordinator, waiting, room, adjacent);
        assertThat(count("SELECT COUNT(*) FROM room_booking WHERE room_id = ?", room)).isEqualTo(2);

        // Juré commun (sup1 dans d1 et d3) dans une autre salle au même moment : conflit de juré.
        Instant d1Start = scheduled == d1 ? ten : adjacent;
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> defenses.schedule(coordinator, d3, other, d1Start))
                .hasFieldOrPropertyWithValue("code", "DEFENSE_BOOKING_CONFLICT");
        assertThat(count("SELECT COUNT(*) FROM room_booking WHERE defense_id = ?", d3)).isZero();
        // Indisponibilité déclarée bloquant un juré.
        Instant evening = at(LocalDate.of(2027, 6, 22), 14, 0);
        defenses.declareUnavailability(x2, evening.minusSeconds(1800), evening.plusSeconds(3600), "Réunion fictive");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> defenses.schedule(coordinator, d3, other, evening))
                .hasFieldOrPropertyWithValue("code", "DEFENSE_BOOKING_CONFLICT");
    }

    @Test
    void verrouSurLOffreSerialiseLesTransactions() throws Exception {
        Actor manager = company("Oujda", "Santé");
        long offerId = pfeOffer(manager, 1);
        Actor s = student("IID", 5);
        long app = apply(s, offerId);
        applications.review(manager, app);
        applications.scheduleInterview(manager, app, clock.instant().plusSeconds(3600), "Salle fictive", null);
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        // Transaction A : prend le verrou de l'offre et le garde.
        Future<?> a = pool.submit(() -> tx.executeWithoutResult(st -> {
            jdbc.queryForObject("SELECT id FROM offer WHERE id = ? FOR UPDATE", Long.class, offerId);
            locked.countDown();
            try {
                release.await(30, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }));
        locked.await(10, TimeUnit.SECONDS);
        // Transaction B : l'acceptation attend la fin de A.
        Future<?> b = pool.submit(() -> applications.accept(manager, app));
        Thread.sleep(700);
        assertThat(b.isDone()).as("B bloquée tant que A détient le verrou").isFalse();
        release.countDown();
        a.get(30, TimeUnit.SECONDS);
        b.get(30, TimeUnit.SECONDS);
        assertThat(jdbc.queryForObject("SELECT status FROM application WHERE id = ?", String.class, app)).isEqualTo("ACCEPTEE");
        pool.shutdown();
    }
}
