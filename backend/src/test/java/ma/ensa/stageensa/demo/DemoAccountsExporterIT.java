package ma.ensa.stageensa.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import ma.ensa.stageensa.accounts.AccountDtos;
import ma.ensa.stageensa.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

class DemoAccountsExporterIT extends IntegrationTest {
    @Autowired private ObjectMapper mapper;
    @Autowired private ApplicationContext context;
    @TempDir Path directory;

    @BeforeEach
    void createExamples() {
        if (jdbc.queryForObject("SELECT COUNT(*) FROM account WHERE role = 'ETUDIANT'", Integer.class) > 0) {
            return;
        }
        var manager = company("Ville fictive", "Services");
        tutor(manager);
        teacher();
        student("GI", 3);
        var inactive = student("GI", 3);
        jdbc.update("UPDATE account SET active = 0 WHERE id = ?", inactive.id());
        accounts.createTeacher(coordinator, new AccountDtos.TeacherCreation(
                "Invitation fictive", "invite@ens.stageensa.example", "Génie"));
        accounts.registerCompany(new AccountDtos.CompanyRegistration("Société fictive", "Énergie", "Ville",
                "Responsable fictif", "RH", "attente@compagnie.stageensa.example", PASSWORD));
        for (String other : new String[]{"hors@fauxstageensa.example", "tiers@stageensa.example.invalid"}) {
            accounts.createTeacher(coordinator, new AccountDtos.TeacherCreation("Hors démo", other, "Génie"));
        }
    }

    private Path target() {
        return directory.resolve("dossier avec espaces/comptes-demo.json");
    }

    private DemoAccountsExporter exporter() {
        return new DemoAccountsExporter(jdbc, mapper, target().toString());
    }

    @Test
    void exporteTousLesComptesFictifsParType() throws IOException {
        var exporter = exporter();
        var rows = exporter.accounts();
        assertThat(rows).extracting(DemoAccountsExporter.Entry::type).containsExactlyInAnyOrder(
                "COORDINATEUR", "RESPONSABLE", "TUTEUR", "ENSEIGNANT", "ETUDIANT", "ETUDIANT",
                "ENSEIGNANT", "RESPONSABLE");
        assertThat(rows).filteredOn(e -> e.type().equals("COORDINATEUR")).singleElement()
                .satisfies(e -> assertThat(e.contexte()).contains("GI", "IID"));
        assertThat(rows).filteredOn(e -> e.type().equals("TUTEUR")).singleElement()
                .satisfies(e -> assertThat(e.contexte()).contains("Entreprise Fictive"));
        assertThat(rows).extracting(DemoAccountsExporter.Entry::contexte).contains(
                "Informatique", "GI · niveau 3", "Société fictive (en attente de validation)");
        assertThat(rows).extracting(DemoAccountsExporter.Entry::etat).containsOnlyOnce("DESACTIVE", "INVITATION");
        exporter.publish(target(), rows);
        exporter.publish(target(), rows);
        assertThat(mapper.readTree(target().toFile())).hasSize(8);
        try (var files = Files.list(target().getParent())) {
            assertThat(files.toList()).containsExactly(target());
        }
    }

    @Test
    void neContientNiMotDePasseNiHash() throws IOException {
        var exporter = exporter();
        exporter.publish(target(), exporter.accounts());
        String text = Files.readString(target());
        assertThat(text.contains(PASSWORD) || text.contains("$2") || text.contains("password")).isFalse();
        for (var row : mapper.readTree(text)) {
            var keys = new HashSet<String>();
            row.fieldNames().forEachRemaining(keys::add);
            assertThat(keys).containsExactlyInAnyOrder("type", "nom", "adresse", "etat", "contexte");
        }
    }

    @Test
    void refuseUneBaseQuiNeFinitPasParDemo() {
        assertThatThrownBy(() -> exporter().run(null)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("_demo");
        assertThat(target()).doesNotExist();
    }

    @Test
    void absentHorsProfilDemo() {
        assertThat(context.getBeansOfType(DemoAccountsExporter.class)).isEmpty();
    }

    @Test
    void sansVariableAucunExport() throws IOException {
        new DemoAccountsExporter(jdbc, mapper, "").run(null);
        assertThat(directory).isEmptyDirectory();
    }
}
