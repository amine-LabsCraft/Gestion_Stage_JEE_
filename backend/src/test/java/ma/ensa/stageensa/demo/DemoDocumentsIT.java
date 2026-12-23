package ma.ensa.stageensa.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import ma.ensa.stageensa.shared.pdf.PdfService;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.time.SchoolTime;
import ma.ensa.stageensa.support.IntegrationTest;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Pièces composées pour la démonstration : elles reprennent le vrai dossier et se déclarent fictives sur chaque page. */
class DemoDocumentsIT extends IntegrationTest {

    @Autowired private SchoolTime schoolTime;

    private record Read(int pages, String text) {
    }

    private Read read(DemoFile file) throws Exception {
        Files.createDirectories(Path.of("target", "exemples"));
        Files.write(Path.of("target", "exemples", file.getName() + "-" + file.getOriginalFilename()), file.getBytes());
        try (PDDocument pdf = Loader.loadPDF(file.getBytes())) {
            PDFTextStripper stripper = new PDFTextStripper();
            for (int page = 1; page <= pdf.getNumberOfPages(); page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                assertThat(stripper.getText(pdf)).as("mention fictive, page " + page).containsIgnoringCase("fictif");
            }
            stripper.setStartPage(1);
            return new Read(pdf.getNumberOfPages(), stripper.getText(pdf).replaceAll("\\s+", " "));
        }
    }

    private String name(Actor actor) {
        return jdbc.queryForObject("SELECT full_name FROM account WHERE id = ?", String.class, actor.id());
    }

    @Test
    void piecesDuDossierComposeesDepuisLesDonnees() throws Exception {
        DemoDocuments pieces = new DemoDocuments(new PdfService(), jdbc, schoolTime);
        Actor manager = company("Casablanca", "Informatique");
        Actor tutor = tutor(manager);
        Actor supervisor = teacher();
        Actor student = student("IID", 5);
        long offerId = pfeOffer(manager, 1);
        String offer = jdbc.queryForObject("SELECT title FROM offer WHERE id = ?", String.class, offerId);
        String company = jdbc.queryForObject("SELECT c.name FROM company c JOIN offer o ON o.company_id = c.id WHERE o.id = ?",
                String.class, offerId);

        Read cv = read(pieces.cv("cv", student));
        assertThat(cv.pages()).as("un CV tient sur une page").isEqualTo(1);
        assertThat(cv.text()).contains(name(student), student.email(), "Cycle ingénieur", "pandas, MySQL, Power BI")
                .containsIgnoringCase("Formation").containsIgnoringCase("Projets académiques");

        Read letter = read(pieces.letter(student, offerId));
        assertThat(letter.pages()).as("une lettre tient sur une page").isEqualTo(1);
        assertThat(letter.text()).contains(name(student), company, "Candidature : " + offer, "Madame, Monsieur,",
                "salutations distinguées", "Khouribga, le ");

        long agreementId = signedAgreement(manager, tutor, student, supervisor, offerId);
        String reference = jdbc.queryForObject("SELECT reference FROM agreement WHERE id = ?", String.class, agreementId);
        for (int number : List.of(1, 2)) {
            Read progress = read(pieces.progress(student, agreementId, number));
            assertThat(progress.text()).contains("Rapport d'avancement n° " + number, reference, name(supervisor), name(tutor),
                    "Version " + number + " présentée", "Terminé", "En cours");
        }
        assertThat(read(pieces.signed(student, agreementId)).text()).contains("Convention signée", reference, company);

        Read report = read(pieces.finalReport(student, agreementId));
        assertThat(report.pages()).as("couverture puis contenu").isGreaterThanOrEqualTo(2);
        assertThat(report.text()).contains(name(supervisor), name(tutor), company, "1. Contexte et besoin", "4. Bilan");
    }

    @Test
    void contenuAdapteALaFiliere() throws Exception {
        DemoDocuments pieces = new DemoDocuments(new PdfService(), jdbc, schoolTime);
        assertThat(read(pieces.cv("cv", student("GI", 3))).text()).contains("Spring Boot, React, Git")
                .doesNotContain("Power BI");
    }
}
