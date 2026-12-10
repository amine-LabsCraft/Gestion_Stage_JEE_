package ma.ensa.stageensa.shared.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

/** Mise en page commune des PDF générés : en-tête d'établissement, titre, pied de page paginé, formats français. */
class PdfServiceTest {

    private final PdfService pdf = new PdfService();

    @Test
    void pieceSimpleAvecEnTeteEtPagination() throws Exception {
        byte[] bytes = pdf.simple("Rapport d'avancement fictif", "Document fictif généré pour la démonstration de StageENSA.");
        Files.createDirectories(Path.of("target"));
        Files.write(Path.of("target", "piece-exemple.pdf"), bytes);
        String text = new PDFTextStripper().getText(Loader.loadPDF(bytes));
        assertThat(text).contains("École Nationale des Sciences Appliquées").contains("RAPPORT D'AVANCEMENT FICTIF")
                .contains("Document fictif généré").contains("Page 1 / 1");
    }

    @Test
    void formatsFrancais() {
        assertThat(PdfService.decimal(new BigDecimal("4000"))).isEqualTo("4 000,00");
        assertThat(PdfService.decimal(new BigDecimal("15.6"))).isEqualTo("15,60");
        assertThat(PdfService.longDate(LocalDate.of(2027, 2, 1))).isEqualTo("1er février 2027");
        assertThat(PdfService.longDate(LocalDate.of(2027, 7, 9))).isEqualTo("9 juillet 2027");
    }
}
