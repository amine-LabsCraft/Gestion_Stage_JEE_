package ma.ensa.stageensa.reporting;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * CSV compatible Excel (UTF-8 avec BOM, séparateur point-virgule, CRLF). Les cellules commençant par
 * {@code = + - @}, une tabulation ou un retour chariot sont préfixées d'une apostrophe pour neutraliser
 * l'interprétation comme formule (injection CSV, F7.4).
 */
public final class Csv {

    private Csv() {
    }

    public static String cell(Object value) {
        if (value == null) {
            return "";
        }
        String s = value.toString();
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) {
            s = "'" + s;
        }
        if (s.contains(";") || s.contains("\"") || s.contains("\n") || s.contains("\r") || s.startsWith("'")) {
            s = "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    public static byte[] build(List<String> header, List<List<Object>> rows) {
        StringBuilder sb = new StringBuilder("﻿");
        sb.append(String.join(";", header.stream().map(Csv::cell).toList())).append("\r\n");
        for (List<Object> row : rows) {
            sb.append(String.join(";", row.stream().map(Csv::cell).toList())).append("\r\n");
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }
}
