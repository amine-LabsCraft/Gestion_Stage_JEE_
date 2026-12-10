package ma.ensa.stageensa.shared.pdf;

import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfTemplate;
import com.lowagie.text.pdf.PdfWriter;
import com.lowagie.text.pdf.draw.LineSeparator;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Composition OpenPDF des documents officiels (convention, procès-verbal, pièces de démonstration).
 * En-tête d'établissement avec cartouche de référence, pied de page paginé « Page x / y ».
 * Police Helvetica en codage Cp1252, qui couvre les caractères accentués du français.
 */
@Service
public class PdfService {

    private static final Color INK = new Color(0x17, 0x2E, 0x32);
    private static final Color MUTED = new Color(0x55, 0x66, 0x69);
    private static final Color TEAL = new Color(0x0B, 0x60, 0x59);
    private static final Color TINT = new Color(0xE8, 0xF1, 0xEE);
    private static final Color RULE = new Color(0xC9, 0xD3, 0xCD);
    private static final float MARGIN_X = 50;
    private static final float MARGIN_TOP = 42;
    private static final float MARGIN_BOTTOM = 62;

    public record Section(String title, Map<String, String> rows) {
    }

    /** Cadre de signature : qualité du signataire, nom éventuel, mention sous le nom. */
    public record Signature(String label, String name, String note) {
        public Signature(String label) {
            this(label, null, null);
        }
    }

    /** Partie à la convention : intitulé et lignes clé/valeur. */
    public record Party(String title, Map<String, String> rows) {
    }

    /** Article : texte d'introduction (facultatif) puis éléments numérotés (facultatifs). */
    public record Article(String title, String text, List<String> items) {
        public Article(String title, String text) {
            this(title, text, List.of());
        }
    }

    /** Convention : cartouche, parties, articles, lieu et date, signatures. */
    public record Convention(String reference, String typeLabel, List<String> meta, List<Party> parties,
                             List<Article> articles, String madeAt, List<Signature> signatures) {
    }

    /** Bloc de contenu d'un document : rubrique clé/valeur, tableau, encadré de résultat ou note. */
    public sealed interface Block permits Fields, Grid, Highlight, Note {
    }

    /** Rubrique titrée de lignes clé/valeur. */
    public record Fields(String title, Map<String, String> rows) implements Block {
    }

    /** Tableau titré à colonnes ; la dernière colonne est alignée à droite (valeurs chiffrées). */
    public record Grid(String title, List<String> headers, float[] widths, List<List<String>> rows) implements Block {
    }

    /** Encadré mettant en valeur des résultats (libellé au-dessus, valeur en grand). */
    public record Highlight(String title, Map<String, String> values) implements Block {
    }

    /** Paragraphe justifié. */
    public record Note(String text) implements Block {
    }

    /** Document officiel : cartouche de référence, titre, blocs, lieu et date, signatures. */
    public record Report(String heading, String subtitle, String refLabel, String reference, List<String> meta,
                         List<Block> blocks, String madeAt, List<Signature> signatures) {
    }

    /** Compose un document officiel (procès-verbal, pièces) avec l'en-tête et le pied de page communs. */
    public byte[] report(Report r) {
        return compose(r.heading() + (r.reference() == null ? "" : " " + r.reference()), r.reference(), (doc) -> {
            letterhead(doc, r.refLabel(), r.reference(), r.meta());
            title(doc, r.heading(), r.subtitle());
            for (Block block : r.blocks()) {
                switch (block) {
                    case Fields f -> {
                        doc.add(sectionTitle(f.title()));
                        PdfPTable table = new PdfPTable(new float[] {30, 70});
                        table.setWidthPercentage(100);
                        for (Map.Entry<String, String> row : f.rows().entrySet()) {
                            table.addCell(rowCell(row.getKey(), font(8.5f, Font.NORMAL, MUTED)));
                            table.addCell(rowCell(row.getValue() == null || row.getValue().isBlank() ? "—"
                                    : row.getValue(), font(9.5f, Font.NORMAL, INK)));
                        }
                        doc.add(table);
                    }
                    case Grid g -> {
                        doc.add(sectionTitle(g.title()));
                        PdfPTable table = new PdfPTable(g.widths());
                        table.setWidthPercentage(100);
                        table.setHeaderRows(1);
                        int last = g.headers().size() - 1;
                        for (int i = 0; i <= last; i++) {
                            PdfPCell h = new PdfPCell(new Phrase(g.headers().get(i), font(8.5f, Font.BOLD, TEAL)));
                            h.setBackgroundColor(TINT);
                            h.setBorder(Rectangle.NO_BORDER);
                            h.setPadding(5);
                            h.setHorizontalAlignment(i == last ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
                            table.addCell(h);
                        }
                        for (List<String> row : g.rows()) {
                            for (int i = 0; i <= last; i++) {
                                PdfPCell c = rowCell(row.get(i), font(9.5f, i == last ? Font.BOLD : Font.NORMAL, INK));
                                c.setHorizontalAlignment(i == last ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
                                c.setPaddingRight(5);
                                table.addCell(c);
                            }
                        }
                        doc.add(table);
                    }
                    case Highlight hl -> {
                        doc.add(sectionTitle(hl.title()));
                        PdfPTable table = new PdfPTable(hl.values().size());
                        table.setWidthPercentage(100);
                        table.setKeepTogether(true);
                        for (Map.Entry<String, String> v : hl.values().entrySet()) {
                            Paragraph p = new Paragraph();
                            p.add(new Chunk(v.getKey().toUpperCase(java.util.Locale.FRENCH) + "\n", font(7.5f, Font.BOLD, MUTED)));
                            p.add(new Chunk(v.getValue(), font(14, Font.BOLD, TEAL)));
                            p.setLeading(17);
                            PdfPCell c = new PdfPCell();
                            c.addElement(p);
                            c.setBackgroundColor(TINT);
                            c.setBorderColor(TEAL);
                            c.setBorderWidth(0.6f);
                            c.setPadding(8);
                            c.setPaddingTop(3);
                            table.addCell(c);
                        }
                        doc.add(table);
                    }
                    case Note n -> doc.add(body(n.text(), 8));
                }
            }
            signatures(doc, r.signatures(), r.madeAt());
        });
    }

    /** Document structuré simple (pièces fictives) : sections clé/valeur, paragraphes et signatures. */
    public byte[] render(String heading, String reference, String subtitle, List<Section> sections,
                         List<String> paragraphs, List<Signature> signatures) {
        List<Block> blocks = new java.util.ArrayList<>();
        sections.forEach(s -> blocks.add(new Fields(s.title(), s.rows())));
        paragraphs.forEach(p -> blocks.add(new Note(p)));
        return report(new Report(heading, subtitle, "Référence", reference, List.of(), blocks, null, signatures));
    }

    /** « 15,60 », « 4 000,00 » : deux décimales, virgule, espace insécable (présent en Cp1252). */
    public static String decimal(java.math.BigDecimal value) {
        java.text.DecimalFormatSymbols symbols = new java.text.DecimalFormatSymbols(java.util.Locale.FRENCH);
        symbols.setGroupingSeparator(' ');
        symbols.setDecimalSeparator(',');
        return new java.text.DecimalFormat("#,##0.00", symbols).format(value);
    }

    /** « 1er février 2027 », « 9 juillet 2027 ». */
    public static String longDate(java.time.LocalDate d) {
        String month = d.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale.FRENCH));
        return (d.getDayOfMonth() == 1 ? "1er" : String.valueOf(d.getDayOfMonth())) + " " + month;
    }

    /** Convention de stage présentée en parties et articles. */
    public byte[] convention(Convention c) {
        return compose("Convention de stage " + c.reference(), "Convention " + c.reference(), (doc) -> {
            letterhead(doc, "Convention n°", c.reference(), c.meta());
            title(doc, "Convention de stage", c.typeLabel());

            Paragraph between = new Paragraph("Entre les soussignés :", font(9.5f, Font.ITALIC, INK));
            between.setSpacingAfter(4);
            doc.add(between);
            for (Party party : c.parties()) {
                PdfPTable table = new PdfPTable(new float[] {28, 72});
                table.setWidthPercentage(100);
                table.setSpacingAfter(6);
                table.setKeepTogether(true);
                PdfPCell head = new PdfPCell(new Phrase(party.title().toUpperCase(java.util.Locale.FRENCH),
                        font(8.5f, Font.BOLD, TEAL)));
                head.setColspan(2);
                head.setBackgroundColor(TINT);
                head.setBorder(Rectangle.NO_BORDER);
                head.setPadding(5);
                table.addCell(head);
                for (Map.Entry<String, String> row : party.rows().entrySet()) {
                    table.addCell(rowCell(row.getKey(), font(8.5f, Font.NORMAL, MUTED)));
                    table.addCell(rowCell(row.getValue() == null || row.getValue().isBlank() ? "—" : row.getValue(),
                            font(9.5f, Font.NORMAL, INK)));
                }
                doc.add(table);
            }
            Paragraph agreed = new Paragraph("Il a été convenu ce qui suit :", font(9.5f, Font.ITALIC, INK));
            agreed.setSpacingBefore(4);
            doc.add(agreed);

            int n = 1;
            for (Article article : c.articles()) {
                // Un article n'est jamais coupé entre deux pages (titre séparé de son texte).
                PdfPCell cell = new PdfPCell();
                cell.setBorder(Rectangle.NO_BORDER);
                cell.setPadding(0);
                cell.setPaddingTop(7);
                Paragraph t = new Paragraph();
                t.add(new Chunk("Article " + n++ + " — ", font(10, Font.BOLD, TEAL)));
                t.add(new Chunk(article.title(), font(10, Font.BOLD, INK)));
                cell.addElement(t);
                if (article.text() != null && !article.text().isBlank()) {
                    cell.addElement(body(article.text(), 1));
                }
                int i = 1;
                for (String item : article.items()) {
                    Paragraph p = new Paragraph(13, i++ + ".   " + item, font(9.5f, Font.NORMAL, INK));
                    p.setIndentationLeft(26);
                    p.setFirstLineIndent(-14);
                    p.setSpacingBefore(1);
                    cell.addElement(p);
                }
                PdfPTable block = new PdfPTable(1);
                block.setWidthPercentage(100);
                block.setKeepTogether(true);
                block.addCell(cell);
                doc.add(block);
            }
            signatures(doc, c.signatures(), c.madeAt());
        });
    }

    /** PDF simple d'une page (pièces fictives du jeu de démonstration). */
    public byte[] simple(String title, String body) {
        return render(title, null, null, List.of(), List.of(body), List.of());
    }

    private interface Body {
        void write(Document doc) throws DocumentException;
    }

    private byte[] compose(String docTitle, String footerLabel, Body content) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, MARGIN_X, MARGIN_X, MARGIN_TOP, MARGIN_BOTTOM);
            PdfWriter writer = PdfWriter.getInstance(doc, out);
            writer.setPdfVersion(PdfWriter.VERSION_1_7);
            // Justification par l'espace entre les mots uniquement (pas de lettres espacées).
            writer.setSpaceCharRatio(PdfWriter.NO_SPACE_CHAR_RATIO);
            writer.setPageEvent(new Footer(footerLabel == null ? "StageENSA" : "StageENSA · " + footerLabel));
            doc.addTitle(docTitle);
            doc.addCreator("StageENSA");
            doc.open();
            content.write(doc);
            doc.close();
            return out.toByteArray();
        } catch (DocumentException | IOException e) {
            throw new IllegalStateException("Génération PDF impossible", e);
        }
    }

    /** En-tête : établissement à gauche, cartouche de référence à droite, filet de couleur. */
    private static void letterhead(Document doc, String refLabel, String reference, List<String> meta)
            throws DocumentException {
        PdfPTable head = new PdfPTable(new float[] {58, 42});
        head.setWidthPercentage(100);

        Paragraph school = new Paragraph();
        school.add(new Chunk("UNIVERSITÉ SULTAN MOULAY SLIMANE\n", font(7.5f, Font.BOLD, MUTED)));
        school.add(new Chunk("École Nationale des Sciences Appliquées\n", font(12, Font.BOLD, INK)));
        school.add(new Chunk("Khouribga\n", font(9.5f, Font.NORMAL, INK)));
        school.add(new Chunk("Coordination des stages · plateforme StageENSA", font(8, Font.NORMAL, TEAL)));
        school.setLeading(13);
        PdfPCell left = new PdfPCell();
        left.addElement(school);
        left.setBorder(Rectangle.NO_BORDER);
        left.setPaddingLeft(0);
        head.addCell(left);

        PdfPCell right = new PdfPCell();
        right.setBorder(Rectangle.NO_BORDER);
        right.setPaddingRight(0);
        if (reference != null) {
            PdfPTable box = new PdfPTable(1);
            box.setWidthPercentage(100);
            Paragraph p = new Paragraph();
            p.add(new Chunk(refLabel + "\n", font(7.5f, Font.BOLD, MUTED)));
            p.add(new Chunk(reference + "\n", font(13, Font.BOLD, TEAL)));
            for (String line : meta) {
                p.add(new Chunk(line + "\n", font(8.5f, Font.NORMAL, INK)));
            }
            p.setLeading(12.5f);
            PdfPCell inner = new PdfPCell();
            inner.addElement(p);
            inner.setBackgroundColor(TINT);
            inner.setBorderColor(TEAL);
            inner.setBorderWidth(0.8f);
            inner.setPadding(8);
            inner.setPaddingTop(4);
            box.addCell(inner);
            right.addElement(box);
        }
        head.addCell(right);
        doc.add(head);

        LineSeparator rule = new LineSeparator(1.4f, 100, TEAL, Element.ALIGN_CENTER, 0);
        Paragraph line = new Paragraph(new Chunk(rule));
        line.setSpacingBefore(2);
        doc.add(line);
    }

    private static void title(Document doc, String heading, String subtitle) throws DocumentException {
        Paragraph t = new Paragraph(heading.toUpperCase(java.util.Locale.FRENCH), font(17, Font.BOLD, INK));
        t.setAlignment(Element.ALIGN_CENTER);
        t.setSpacingBefore(12);
        doc.add(t);
        Paragraph s = new Paragraph(subtitle == null ? " " : subtitle, font(11, Font.BOLD, TEAL));
        s.setAlignment(Element.ALIGN_CENTER);
        s.setSpacingAfter(12);
        doc.add(s);
    }

    private static Paragraph sectionTitle(String text) {
        Paragraph st = new Paragraph(text, font(10.5f, Font.BOLD, TEAL));
        st.setSpacingBefore(10);
        st.setSpacingAfter(4);
        return st;
    }

    private static Paragraph body(String text, float spacingBefore) {
        Paragraph p = new Paragraph(13, text, font(9.5f, Font.NORMAL, INK));
        p.setAlignment(Element.ALIGN_JUSTIFIED);
        p.setSpacingBefore(spacingBefore);
        return p;
    }

    /** Cadres de signature, précédés de la mention de lieu et date ; l'ensemble reste sur une même page. */
    private static void signatures(Document doc, List<Signature> signatures, String madeAt) throws DocumentException {
        if (signatures.isEmpty()) {
            return;
        }
        PdfPTable sig = new PdfPTable(signatures.size());
        sig.setWidthPercentage(100);
        sig.setSpacingBefore(madeAt == null ? 12 : 8);
        sig.setKeepTogether(true);
        if (madeAt != null) {
            PdfPCell lead = new PdfPCell(new Phrase(madeAt, font(9.5f, Font.NORMAL, INK)));
            lead.setColspan(signatures.size());
            lead.setBorder(Rectangle.NO_BORDER);
            lead.setPaddingLeft(0);
            lead.setPaddingBottom(8);
            sig.addCell(lead);
        }
        for (Signature s : signatures) {
            Paragraph p = new Paragraph();
            p.add(new Chunk(s.label() + "\n", font(9, Font.BOLD, TEAL)));
            if (s.name() != null) {
                p.add(new Chunk(s.name() + "\n", font(9.5f, Font.BOLD, INK)));
            }
            if (s.note() != null) {
                p.add(new Chunk(s.note(), font(7.5f, Font.ITALIC, MUTED)));
            }
            p.setLeading(12.5f);
            PdfPCell c = new PdfPCell();
            c.addElement(p);
            c.setBorderColor(RULE);
            c.setPadding(7);
            c.setPaddingTop(3);
            c.setMinimumHeight(92);
            sig.addCell(c);
        }
        doc.add(sig);
    }

    private static PdfPCell rowCell(String text, Font font) {
        PdfPCell c = new PdfPCell(new Phrase(text, font));
        c.setBorder(Rectangle.BOTTOM);
        c.setBorderColor(RULE);
        c.setBorderWidth(0.5f);
        c.setPaddingTop(3.5f);
        c.setPaddingBottom(5);
        c.setPaddingLeft(5);
        return c;
    }

    private static Font font(float size, int style, Color color) {
        return FontFactory.getFont(FontFactory.HELVETICA, BaseFont.CP1252, BaseFont.NOT_EMBEDDED, size, style, color);
    }

    /** Pied de page : libellé à gauche, « Page x / y » à droite, mention de provenance centrée en dessous. */
    private static final class Footer extends PdfPageEventHelper {
        private final String label;
        private PdfTemplate total;
        private BaseFont base;

        Footer(String label) {
            this.label = label;
        }

        @Override
        public void onOpenDocument(PdfWriter writer, Document document) {
            total = writer.getDirectContent().createTemplate(24, 10);
            try {
                base = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.CP1252, BaseFont.NOT_EMBEDDED);
            } catch (DocumentException | IOException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfContentByte cb = writer.getDirectContent();
            float left = document.left();
            float right = document.right();
            float y = document.bottom() - 26;
            cb.saveState();
            cb.setColorStroke(RULE);
            cb.setLineWidth(0.5f);
            cb.moveTo(left, y + 12);
            cb.lineTo(right, y + 12);
            cb.stroke();
            cb.restoreState();
            Font small = font(7.5f, Font.NORMAL, MUTED);
            ColumnText.showTextAligned(cb, Element.ALIGN_LEFT, new Phrase(label, small), left, y, 0);
            ColumnText.showTextAligned(cb, Element.ALIGN_CENTER,
                    new Phrase("Document généré à partir de la version enregistrée du dossier", small),
                    (left + right) / 2, y - 10, 0);
            String page = "Page " + writer.getPageNumber() + " / ";
            float width = base.getWidthPoint(page, 7.5f);
            float x = right - width - 12;
            ColumnText.showTextAligned(cb, Element.ALIGN_LEFT, new Phrase(page, small), x, y, 0);
            cb.addTemplate(total, x + width, y);
        }

        @Override
        public void onCloseDocument(PdfWriter writer, Document document) {
            total.beginText();
            total.setFontAndSize(base, 7.5f);
            total.setColorFill(MUTED);
            total.setTextMatrix(0, 0);
            total.showText(String.valueOf(writer.getPageNumber() - 1));
            total.endText();
        }
    }
}
