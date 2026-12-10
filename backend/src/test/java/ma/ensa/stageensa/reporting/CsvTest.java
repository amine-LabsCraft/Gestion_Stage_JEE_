package ma.ensa.stageensa.reporting;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/** F7.4 : CSV lisible par Excel et neutralisation des formules (injection CSV). */
class CsvTest {

    @Test
    void neutraliseLesFormules() {
        assertThat(Csv.cell("=HYPERLINK(\"x\")")).isEqualTo("\"'=HYPERLINK(\"\"x\"\")\"");
        assertThat(Csv.cell("+33")).isEqualTo("\"'+33\"");
        assertThat(Csv.cell("-1")).isEqualTo("\"'-1\"");
        assertThat(Csv.cell("@SUM(A1)")).isEqualTo("\"'@SUM(A1)\"");
        assertThat(Csv.cell("Texte normal")).isEqualTo("Texte normal");
        assertThat(Csv.cell(null)).isEmpty();
    }

    @Test
    void echappeSeparateursEtGuillemets() {
        assertThat(Csv.cell("a;b")).isEqualTo("\"a;b\"");
        assertThat(Csv.cell("dit \"oui\"")).isEqualTo("\"dit \"\"oui\"\"\"");
        assertThat(Csv.cell("ligne\nsuivante")).isEqualTo("\"ligne\nsuivante\"");
    }

    @Test
    void bomEtFinsDeLigneCrlf() {
        String s = new String(Csv.build(List.of("Nom", "Ville"), List.of(List.of("Étudiant", "Khouribga"))),
                StandardCharsets.UTF_8);
        assertThat(s).startsWith("﻿Nom;Ville\r\n").endsWith("Étudiant;Khouribga\r\n");
    }
}
