package ma.ensa.stageensa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import ma.ensa.stageensa.reporting.ReportingQueries;
import ma.ensa.stageensa.reporting.YearAdminService;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * D12 (diagnostic du 12 décembre 2026) : RG5, RG47 et RG48. Supprimer un étudiant sans candidature
 * ne doit pas modifier les effectifs d'une année archivée ; la suppression reste possible ailleurs.
 */
class ArchivedAccountIT extends IntegrationTest {

    @Autowired YearAdminService yearAdmin;
    @Autowired ReportingQueries reporting;
    @Autowired TransactionTemplate tx;

    private long students(long yearId) {
        return reporting.coordinator(coordinator, yearId, programId("IID")).placement().getFirst().students();
    }

    private String csv(long yearId) {
        return new String(reporting.export(coordinator, "students-without-internship", yearId, programId("IID")).content(),
                StandardCharsets.UTF_8);
    }

    @Test
    void effectifsArchivesStablesEtSuppressionEncorePossibleAilleurs() throws Exception {
        Actor kept = student("IID", 2);
        Actor raced = student("IID", 2);
        Actor removable = student("IID", 3);
        long old = jdbc.queryForObject("SELECT id FROM academic_year WHERE is_current = 1", Long.class);

        // Suppression encore autorisée : année non archivée, aucune candidature.
        accounts.delete(coordinator, removable.id());
        assertThat(count("SELECT COUNT(*) FROM account WHERE id = ?", removable.id())).isZero();

        long next = yearAdmin.openNextYear(coordinator);
        // Course avec l'archivage : la transaction d'archivage garde son verrou exclusif ; la suppression attend,
        // puis voit l'année archivée et refuse (aucune écriture partielle).
        var archived = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var archiving = pool.submit(() -> tx.executeWithoutResult(s -> {
                yearAdmin.archive(coordinator, old);
                archived.countDown();
                try {
                    release.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
            assertThat(archived.await(10, TimeUnit.SECONDS)).isTrue();
            var deleting = pool.submit(() -> {
                try {
                    accounts.delete(coordinator, raced.id());
                    return "OK";
                } catch (BusinessException e) {
                    return e.code();
                }
            });
            Thread.sleep(400);
            assertThat(deleting.isDone()).as("la suppression attend la fin de l'archivage").isFalse();
            release.countDown();
            archiving.get(10, TimeUnit.SECONDS);
            assertThat(deleting.get(10, TimeUnit.SECONDS)).isEqualTo("ACCOUNT_ARCHIVED");
        }

        long before = students(old);
        String csvBefore = csv(old);
        long auditBefore = count("SELECT COUNT(*) FROM audit_event");
        assertThatThrownBy(() -> accounts.delete(coordinator, kept.id()))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("code", "ACCOUNT_ARCHIVED");
        assertThat(students(old)).isEqualTo(before).isEqualTo(2);
        assertThat(csv(old)).isEqualTo(csvBefore).contains(kept.name()).contains(raced.name());
        assertThat(count("SELECT COUNT(*) FROM enrollment WHERE student_id = ?", kept.id())).isEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM audit_event")).isEqualTo(auditBefore);
        assertThat(count("SELECT COUNT(*) FROM account WHERE id IN (?, ?) AND active = 1", kept.id(), raced.id())).isEqualTo(2);

        // La voie proposée reste ouverte : la désactivation conserve l'historique et les effectifs.
        accounts.setActive(coordinator, kept.id(), false, "Départ de l'école (fictif)");
        assertThat(students(old)).isEqualTo(before);

        // Un étudiant inscrit seulement sur la nouvelle année peut encore être supprimé.
        Actor fresh = student("IID", 3);
        assertThat(count("SELECT COUNT(*) FROM enrollment WHERE student_id = ? AND year_id = ?", fresh.id(), next)).isOne();
        accounts.delete(coordinator, fresh.id());
        assertThat(count("SELECT COUNT(*) FROM account WHERE id = ?", fresh.id())).isZero();
    }
}
