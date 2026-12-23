package ma.ensa.stageensa.shared.pdf;

import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfName;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfString;
import com.lowagie.text.pdf.PdfTemplate;
import com.lowagie.text.pdf.PdfWriter;
import com.lowagie.text.pdf.draw.LineSeparator;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Composition OpenPDF des documents : convention, procès-verbal, rapports, CV et lettre.
 * Tous partagent l'identité de l'école (bandeau marine, titres à empattements, filet rouge), un pied de page
 * paginé et des polices incorporées : le rendu ne dépend pas du poste qui ouvre le fichier.
 */
@Service
public class PdfService {

    private static final Color INK = new Color(0x10, 0x2E, 0x4B);
    private static final Color NAVY = new Color(0x0D, 0x35, 0x54);
    private static final Color BLUE = new Color(0x06, 0x4B, 0x91);
    private static final Color RED = new Color(0xBF, 0x16, 0x34);
    private static final Color MUTED = new Color(0x48, 0x5F, 0x77);
    private static final Color TINT = new Color(0xEF, 0xF5, 0xFB);
    private static final Color RULE = new Color(0xB7, 0xCD, 0xE3);

    private static final float MARGIN_X = 51;
    private static final float MARGIN_TOP = 34;
    /** À partir de la deuxième page, la marge haute accueille le rappel du document. */
    private static final float MARGIN_TOP_NEXT = 66;
    private static final float MARGIN_BOTTOM = 56;

    private static final String SCHOOL = "École Nationale des Sciences Appliquées de Khouribga";
    private static final String GENERATED = "Document généré à partir de la version enregistrée du dossier";

    private static final BaseFont TITLE = base("texgyrepagella-bold.otf");
    private static final BaseFont REGULAR = base("texgyreheros-regular.otf");
    private static final BaseFont BOLD = base("texgyreheros-bold.otf");
    private static final byte[] LOGO_UNIVERSITY = resource("universite.png");
    private static final byte[] LOGO_SCHOOL = resource("ensa.png");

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

    /** Convention : référence, objet, repères (dates et lieu), parties, articles, lieu et date, signatures. */
    public record Convention(String reference, String typeLabel, String year, String subject, Map<String, String> keyFacts,
                             List<Party> parties, List<Article> articles, String madeAt, List<Signature> signatures) {
    }

    /** Bloc de contenu d'un document. */
    public sealed interface Block permits Fields, Grid, Highlight, Note, Steps, Entry {
    }

    /** Rubrique titrée de lignes clé/valeur. */
    public record Fields(String title, Map<String, String> rows) implements Block {
    }

    /** Tableau titré à colonnes ; {@code numeric} aligne la dernière colonne à droite. */
    public record Grid(String title, List<String> headers, float[] widths, List<List<String>> rows, boolean numeric)
            implements Block {
        public Grid(String title, List<String> headers, float[] widths, List<List<String>> rows) {
            this(title, headers, widths, rows, true);
        }
    }

    /** Bandeau de repères (libellé au-dessus, valeur en dessous) ; {@code large} pour un résultat. */
    public record Highlight(String title, Map<String, String> values, boolean large) implements Block {
        public Highlight(String title, Map<String, String> values) {
            this(title, values, true);
        }
    }

    /** Paragraphe, avec un titre facultatif. */
    public record Note(String title, String text) implements Block {
        public Note(String text) {
            this(null, text);
        }
    }

    /** Liste numérotée titrée. */
    public record Steps(String title, List<String> items) implements Block {
    }

    /** Entrée de CV : intitulé, période, précision et points. {@code section} ouvre une nouvelle rubrique. */
    public record Entry(String section, String title, String period, String detail, List<String> points)
            implements Block {
    }

    /** Document officiel : référence, titre, blocs, lieu et date, signatures. */
    public record Report(String heading, String subtitle, String refLabel, String reference, List<String> meta,
                         List<Block> blocks, String madeAt, List<Signature> signatures) {
    }

    /** Identité placée en tête d'un CV ou d'une lettre. */
    public record Person(String name, String title, List<String> contacts) {
    }

    /** Lettre : destinataire, lieu et date, objet, paragraphes. */
    public record Letter(Person from, List<String> to, String madeAt, String subject, List<String> paragraphs) {
    }

    /** Page de couverture d'un rapport : personnes en deux colonnes, année en bas. */
    public record Cover(String kind, String title, String subtitle, String program, Map<String, String> authors,
                        Map<String, String> supervisors, String year) {
    }

    // -------------------------------------------------------------- documents

    /** Compose un document officiel (procès-verbal, rapport d'avancement) à l'en-tête de l'école. */
    public byte[] report(Report r) {
        String footer = r.reference() == null ? r.heading() : r.reference();
        String docTitle = r.heading() + (r.reference() == null ? "" : " " + r.reference());
        return compose(new Frame(docTitle, footer, GENERATED, r.heading(), NAVY), (doc, writer) -> {
            letterhead(doc);
            references(doc, String.join("   ·   ", r.meta()), r.reference());
            title(doc, r.heading(), r.subtitle());
            blocks(doc, r.blocks());
            signatures(doc, r.signatures(), r.madeAt());
        });
    }

    /** PDF simple d'une page (pièces fictives des tests). */
    public byte[] simple(String title, String body) {
        return report(new Report(title, null, "Référence", null, List.of(), List.of(new Note(body)), null, List.of()));
    }

    /** Convention de stage présentée en parties et articles. */
    public byte[] convention(Convention c) {
        Frame frame = new Frame("Convention de stage " + c.reference(), "Convention " + c.reference(), GENERATED,
                "Convention de stage", NAVY);
        return compose(frame, (doc, writer) -> {
            letterhead(doc);
            references(doc, c.typeLabel() + "   ·   " + c.year(), c.reference());
            title(doc, "Convention de stage", c.subject());
            doc.add(ribbon(c.keyFacts(), false));

            doc.add(sectionTitle("Parties à la convention"));
            int last = c.parties().size() - 1;
            for (int i = 0; i <= last; i++) {
                PdfPTable table = pairs(c.parties().get(i).rows());
                PdfPCell head = cell(new Phrase(c.parties().get(i).title(), font(BOLD, 10, BLUE)));
                head.setColspan(2);
                head.setPaddingBottom(4);
                PdfPTable party = new PdfPTable(1);
                party.setWidthPercentage(100);
                party.setKeepTogether(true);
                party.setSpacingBefore(i == 0 ? 2 : 8);
                party.addCell(head);
                PdfPCell body = new PdfPCell(table);
                body.setBorder(i == last ? Rectangle.NO_BORDER : Rectangle.BOTTOM);
                body.setBorderColor(RULE);
                body.setBorderWidth(0.7f);
                body.setPadding(0);
                body.setPaddingBottom(i == last ? 0 : 7);
                party.addCell(body);
                doc.add(party);
            }

            int n = 1;
            for (Article article : c.articles()) {
                // Un article n'est jamais coupé entre deux pages (titre séparé de son texte).
                PdfPCell cell = cell(null);
                cell.setPaddingTop(11);
                cell.addElement(sectionTitle("Article " + n++ + ". " + article.title()));
                if (article.text() != null && !article.text().isBlank()) {
                    cell.addElement(body(article.text(), 0));
                }
                numbered(article.items()).forEach(cell::addElement);
                doc.add(together(cell));
            }
            signatures(doc, c.signatures(), c.madeAt());
        });
    }

    /** Curriculum vitæ : identité, accroche puis rubriques. */
    public byte[] cv(Person person, String summary, List<Block> blocks, String note) {
        return compose(new Frame("CV " + person.name(), "Curriculum vitæ", note, person.name(), BLUE), (doc, writer) -> {
            person(doc, person);
            doc.add(body(summary, 12));
            blocks(doc, blocks);
        });
    }

    /** Lettre de motivation. */
    public byte[] letter(Letter l, String note) {
        Frame frame = new Frame("Lettre de motivation " + l.from().name(), "Lettre de motivation", note, l.from().name(),
                BLUE);
        return compose(frame, (doc, writer) -> {
            person(doc, l.from());
            for (int i = 0; i < l.to().size(); i++) {
                Paragraph p = new Paragraph(15, l.to().get(i), font(i == 0 ? BOLD : REGULAR, 10, INK));
                p.setIndentationLeft(270);
                p.setSpacingBefore(i == 0 ? 20 : 0);
                doc.add(p);
            }
            Paragraph date = body(l.madeAt(), 10);
            date.setIndentationLeft(270);
            doc.add(date);
            Paragraph subject = sectionTitle(l.subject());
            subject.setSpacingBefore(26);
            subject.setSpacingAfter(4);
            doc.add(subject);
            for (String text : l.paragraphs()) {
                Paragraph p = new Paragraph(16, text, font(REGULAR, 10, INK));
                p.setSpacingBefore(10);
                doc.add(p);
            }
            Paragraph name = new Paragraph(l.from().name(), font(BOLD, 10.5f, NAVY));
            name.setAlignment(Element.ALIGN_RIGHT);
            name.setSpacingBefore(30);
            doc.add(name);
        });
    }

    /** Rapport : couverture de l'école puis contenu sur une nouvelle page. */
    public byte[] coveredReport(Cover cover, List<Block> blocks, String note) {
        return compose(new Frame(cover.title(), cover.kind(), note, cover.title(), NAVY), (doc, writer) -> {
            letterhead(doc);
            Paragraph program = new Paragraph(cover.program(), font(REGULAR, 9.5f, MUTED));
            program.setAlignment(Element.ALIGN_CENTER);
            program.setSpacingBefore(10);
            doc.add(program);

            PdfContentByte cb = writer.getDirectContent();
            ColumnText middle = new ColumnText(cb);
            middle.setSimpleColumn(MARGIN_X + 12, 330, PageSize.A4.getWidth() - MARGIN_X - 12, 640);
            middle.addElement(centered(cover.kind().toUpperCase(java.util.Locale.FRENCH), font(BOLD, 10, BLUE), 14, 0));
            middle.addElement(centered(cover.title(), font(TITLE, 28, NAVY), 35, 16));
            middle.addElement(centered(cover.subtitle(), font(REGULAR, 13, INK), 19, 14));
            Paragraph accent = new Paragraph(new Chunk(new LineSeparator(2.6f, 8, RED, Element.ALIGN_CENTER, 0)));
            accent.setSpacingBefore(12);
            middle.addElement(accent);
            middle.go();

            line(cb, 262, RULE, 0.9f);
            people(cb, "Réalisé par", cover.authors(), MARGIN_X, 248);
            people(cb, "Encadrement", cover.supervisors(), 312, 248);
            ColumnText.showTextAligned(cb, Element.ALIGN_CENTER, new Phrase("Année universitaire", font(REGULAR, 9, MUTED)),
                    PageSize.A4.getWidth() / 2, 108, 0);
            ColumnText.showTextAligned(cb, Element.ALIGN_CENTER, new Phrase(cover.year(), font(TITLE, 13, NAVY)),
                    PageSize.A4.getWidth() / 2, 90, 0);
            doc.newPage();
            blocks(doc, blocks);
        });
    }

    /** « 15,60 », « 4 000,00 » : deux décimales, virgule, espace insécable. */
    public static String decimal(java.math.BigDecimal value) {
        java.text.DecimalFormatSymbols symbols = new java.text.DecimalFormatSymbols(java.util.Locale.FRENCH);
        symbols.setGroupingSeparator('\u00A0');
        symbols.setDecimalSeparator(',');
        return new java.text.DecimalFormat("#,##0.00", symbols).format(value);
    }

    /** « 1er février 2027 », « 9 juillet 2027 ». */
    public static String longDate(java.time.LocalDate d) {
        String month = d.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale.FRENCH));
        return (d.getDayOfMonth() == 1 ? "1er" : String.valueOf(d.getDayOfMonth())) + " " + month;
    }

    // ------------------------------------------------------------ composition

    private interface Body {
        void write(Document doc, PdfWriter writer) throws DocumentException;
    }

    /** Éléments répétés sur les pages : pied de page, rappel du titre à partir de la page 2, couleur du bandeau. */
    private record Frame(String docTitle, String footer, String note, String running, Color band) {
    }

    private byte[] compose(Frame frame, Body content) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, MARGIN_X, MARGIN_X, MARGIN_TOP, MARGIN_BOTTOM);
            PdfWriter writer = PdfWriter.getInstance(doc, out);
            writer.setPdfVersion(PdfWriter.VERSION_1_7);
            writer.setPageEvent(new PageFrame(frame));
            doc.addTitle(frame.docTitle());
            doc.addCreator("StageENSA");
            writer.getExtraCatalog().put(PdfName.LANG, new PdfString("fr-FR"));
            doc.open();
            // Prend effet à la page suivante.
            doc.setMargins(MARGIN_X, MARGIN_X, MARGIN_TOP_NEXT, MARGIN_BOTTOM);
            content.write(doc, writer);
            doc.close();
            return out.toByteArray();
        } catch (DocumentException | IOException e) {
            throw new IllegalStateException("Génération PDF impossible", e);
        }
    }

    /** En-tête : logos de l'université et de l'école de part et d'autre de leurs noms. */
    private static void letterhead(Document doc) throws DocumentException {
        PdfPTable head = new PdfPTable(new float[] {20, 60, 20});
        head.setWidthPercentage(100);
        head.addCell(logo(LOGO_UNIVERSITY));
        PdfPCell names = cell(null);
        names.setVerticalAlignment(Element.ALIGN_MIDDLE);
        names.addElement(centered("Université Sultan Moulay Slimane", font(REGULAR, 9.5f, NAVY), 12, 0));
        names.addElement(centered("ENSA Khouribga", font(TITLE, 17, NAVY), 20, 1));
        names.addElement(centered(SCHOOL, font(REGULAR, 8, MUTED), 11, 2));
        names.setPaddingBottom(4);
        head.addCell(names);
        head.addCell(logo(LOGO_SCHOOL));
        for (PdfPCell c : head.getRow(0).getCells()) {
            c.setBorder(Rectangle.BOTTOM);
            c.setBorderColor(RULE);
            c.setBorderWidth(0.9f);
            c.setPaddingBottom(9);
        }
        doc.add(head);
    }

    private static PdfPCell logo(byte[] png) {
        try {
            Image image = Image.getInstance(png);
            image.scaleToFit(84, 52);
            PdfPCell c = new PdfPCell(image);
            c.setBorder(Rectangle.NO_BORDER);
            c.setHorizontalAlignment(Element.ALIGN_CENTER);
            c.setVerticalAlignment(Element.ALIGN_MIDDLE);
            return c;
        } catch (IOException e) {
            throw new IllegalStateException("Logo illisible", e);
        }
    }

    /** Ligne de contexte à gauche, référence du document à droite. */
    private static void references(Document doc, String context, String reference) throws DocumentException {
        if (context.isBlank() && reference == null) {
            return;
        }
        PdfPTable line = new PdfPTable(new float[] {62, 38});
        line.setWidthPercentage(100);
        line.setSpacingBefore(10);
        line.addCell(cell(new Phrase(context, font(BOLD, 9, BLUE))));
        PdfPCell right = cell(new Phrase(reference == null ? "" : reference, font(BOLD, 9, BLUE)));
        right.setHorizontalAlignment(Element.ALIGN_RIGHT);
        line.addCell(right);
        doc.add(line);
    }

    private static void title(Document doc, String heading, String subtitle) throws DocumentException {
        Paragraph t = new Paragraph(28, heading, font(TITLE, 23, NAVY));
        t.setSpacingBefore(2);
        doc.add(t);
        if (subtitle != null) {
            Paragraph s = new Paragraph(15, subtitle, font(REGULAR, 11, MUTED));
            s.setSpacingBefore(3);
            doc.add(s);
        }
        accent(doc);
    }

    private static void person(Document doc, Person person) throws DocumentException {
        Paragraph name = new Paragraph(34, person.name(), font(TITLE, 27, NAVY));
        doc.add(name);
        Paragraph title = new Paragraph(16, person.title(), font(BOLD, 11.5f, BLUE));
        title.setSpacingBefore(4);
        doc.add(title);
        Paragraph contacts = new Paragraph(14, String.join("     |     ", person.contacts()), font(REGULAR, 9.5f, MUTED));
        contacts.setSpacingBefore(5);
        doc.add(contacts);
        accent(doc);
    }

    /** Filet rouge court : rappel de la page de connexion. */
    private static void accent(Document doc) throws DocumentException {
        doc.add(new Paragraph(9, new Chunk(new LineSeparator(2.4f, 7, RED, Element.ALIGN_LEFT, 0))));
    }

    private static void blocks(Document doc, List<Block> blocks) throws DocumentException {
        for (Block block : blocks) {
            switch (block) {
                case Fields f -> {
                    doc.add(sectionTitle(f.title()));
                    doc.add(pairs(f.rows()));
                }
                case Grid g -> {
                    doc.add(sectionTitle(g.title()));
                    doc.add(grid(g));
                }
                case Highlight h -> {
                    if (h.title() != null) {
                        doc.add(sectionTitle(h.title()));
                    }
                    doc.add(ribbon(h.values(), h.large()));
                }
                case Note n -> {
                    if (n.title() != null) {
                        doc.add(sectionTitle(n.title()));
                    }
                    doc.add(body(n.text(), n.title() == null ? 9 : 0));
                }
                case Steps s -> {
                    doc.add(sectionTitle(s.title()));
                    for (Paragraph p : numbered(s.items())) {
                        doc.add(p);
                    }
                }
                case Entry e -> doc.add(entry(e));
            }
        }
    }

    private static PdfPTable grid(Grid g) {
        PdfPTable table = new PdfPTable(g.widths());
        table.setWidthPercentage(100);
        table.setHeaderRows(1);
        table.setSpacingBefore(3);
        int last = g.headers().size() - 1;
        for (int i = 0; i <= last; i++) {
            PdfPCell h = cell(new Phrase(g.headers().get(i), font(BOLD, 9, Color.WHITE)));
            h.setBackgroundColor(NAVY);
            h.setPadding(7);
            h.setHorizontalAlignment(g.numeric() && i == last ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
            table.addCell(h);
        }
        for (List<String> row : g.rows()) {
            for (int i = 0; i <= last; i++) {
                boolean number = g.numeric() && i == last;
                PdfPCell c = new PdfPCell(new Phrase(row.get(i), font(number ? BOLD : REGULAR, 9.5f, INK)));
                c.setBorder(Rectangle.BOTTOM);
                c.setBorderColor(RULE);
                c.setBorderWidth(0.7f);
                c.setPadding(7);
                c.setHorizontalAlignment(number ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
                table.addCell(c);
            }
        }
        return table;
    }

    private static PdfPTable ribbon(Map<String, String> values, boolean large) {
        PdfPTable table = new PdfPTable(values.size());
        table.setWidthPercentage(100);
        table.setKeepTogether(true);
        table.setSpacingBefore(5);
        for (Map.Entry<String, String> v : values.entrySet()) {
            PdfPCell c = cell(null);
            c.addElement(new Paragraph(12, v.getKey(), font(REGULAR, 8.5f, MUTED)));
            c.addElement(new Paragraph(large ? 21 : 15, blank(v.getValue()),
                    large ? font(TITLE, 16, NAVY) : font(BOLD, 10, NAVY)));
            c.setBackgroundColor(TINT);
            c.setPaddingLeft(13);
            c.setPaddingRight(6);
            c.setPaddingTop(6);
            c.setPaddingBottom(11);
            table.addCell(c);
        }
        return table;
    }

    private static PdfPTable pairs(Map<String, String> rows) {
        PdfPTable table = new PdfPTable(new float[] {27, 73});
        table.setWidthPercentage(100);
        for (Map.Entry<String, String> row : rows.entrySet()) {
            for (Phrase text : List.of(new Phrase(row.getKey(), font(REGULAR, 9.5f, MUTED)),
                    new Phrase(blank(row.getValue()), font(REGULAR, 9.5f, INK)))) {
                PdfPCell c = cell(text);
                c.setPaddingBottom(4);
                c.setLeading(12.5f, 0);
                table.addCell(c);
            }
        }
        return table;
    }

    private static PdfPTable entry(Entry e) {
        PdfPCell all = cell(null);
        if (e.section() != null) {
            PdfPCell title = cell(new Phrase(e.section(), font(TITLE, 13, NAVY)));
            title.setBorder(Rectangle.BOTTOM);
            title.setBorderColor(RULE);
            title.setBorderWidth(0.8f);
            title.setPaddingBottom(6);
            PdfPTable section = new PdfPTable(1);
            section.setWidthPercentage(100);
            section.setSpacingAfter(7);
            section.addCell(title);
            all.addElement(section);
        }
        all.setPaddingTop(e.section() != null ? 15 : 9);
        PdfPTable head = new PdfPTable(new float[] {74, 26});
        head.setWidthPercentage(100);
        head.addCell(cell(new Phrase(e.title(), font(BOLD, 10, INK))));
        PdfPCell period = cell(new Phrase(e.period() == null ? "" : e.period(), font(BOLD, 9, BLUE)));
        period.setHorizontalAlignment(Element.ALIGN_RIGHT);
        head.addCell(period);
        all.addElement(head);
        if (e.detail() != null) {
            all.addElement(new Paragraph(13, e.detail(), font(REGULAR, 9.5f, MUTED)));
        }
        for (String point : e.points()) {
            Paragraph p = new Paragraph(14, "•   ", font(BOLD, 9.5f, BLUE));
            p.add(new Chunk(point, font(REGULAR, 9.5f, INK)));
            p.setIndentationLeft(17);
            p.setFirstLineIndent(-11);
            p.setSpacingBefore(2);
            all.addElement(p);
        }
        return together(all);
    }

    private static List<Paragraph> numbered(List<String> items) {
        List<Paragraph> out = new java.util.ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            Paragraph p = new Paragraph(14, (i + 1) + ". ", font(BOLD, 9.5f, BLUE));
            p.add(new Chunk(items.get(i), font(REGULAR, 9.5f, INK)));
            p.setIndentationLeft(20);
            p.setFirstLineIndent(-14);
            p.setSpacingBefore(3);
            out.add(p);
        }
        return out;
    }

    /** Cadres de signature, précédés de la mention de lieu et date ; l'ensemble reste sur une même page. */
    private static void signatures(Document doc, List<Signature> signatures, String madeAt) throws DocumentException {
        if (signatures.isEmpty()) {
            return;
        }
        PdfPTable sig = new PdfPTable(signatures.size());
        sig.setWidthPercentage(100);
        sig.setSpacingBefore(18);
        sig.setKeepTogether(true);
        if (madeAt != null) {
            PdfPCell lead = cell(new Phrase(madeAt, font(REGULAR, 9.5f, INK)));
            lead.setColspan(signatures.size());
            lead.setPaddingBottom(9);
            sig.addCell(lead);
        }
        for (int i = 0; i < signatures.size(); i++) {
            Signature s = signatures.get(i);
            PdfPCell c = frame(i, Rectangle.TOP);
            c.addElement(new Paragraph(13, s.label(), font(BOLD, 9.5f, NAVY)));
            c.addElement(new Paragraph(13, s.name() == null ? " " : s.name(), font(REGULAR, 9, INK)));
            c.setFixedHeight(74);
            sig.addCell(c);
        }
        for (int i = 0; i < signatures.size(); i++) {
            PdfPCell c = frame(i, Rectangle.NO_BORDER);
            c.addElement(new Paragraph(11, signatures.get(i).note() == null ? " " : signatures.get(i).note(),
                    font(REGULAR, 8, MUTED)));
            sig.addCell(c);
        }
        doc.add(sig);
    }

    private static PdfPCell frame(int column, int border) {
        PdfPCell c = new PdfPCell();
        c.setBorder(border | (column == 0 ? Rectangle.NO_BORDER : Rectangle.LEFT));
        c.setUseVariableBorders(true);
        c.setBorderColorTop(NAVY);
        c.setBorderWidthTop(border == Rectangle.TOP ? 1.2f : 0);
        c.setBorderColorLeft(RULE);
        c.setBorderWidthLeft(column == 0 ? 0 : 0.8f);
        c.setPaddingLeft(column == 0 ? 0 : 9);
        c.setPaddingTop(4);
        return c;
    }

    private static void people(PdfContentByte cb, String label, Map<String, String> people, float x, float top)
            throws DocumentException {
        ColumnText column = new ColumnText(cb);
        column.setSimpleColumn(x, 124, x + 232, top);
        column.addElement(new Paragraph(13, label, font(REGULAR, 9, MUTED)));
        for (Map.Entry<String, String> p : people.entrySet()) {
            Paragraph name = new Paragraph(15, p.getKey(), font(BOLD, 11, NAVY));
            name.setSpacingBefore(6);
            column.addElement(name);
            column.addElement(new Paragraph(12, p.getValue(), font(REGULAR, 9, MUTED)));
        }
        column.go();
    }

    private static Paragraph sectionTitle(String text) {
        Paragraph st = new Paragraph(17, text, font(TITLE, 13, NAVY));
        st.setSpacingBefore(12);
        st.setSpacingAfter(4);
        return st;
    }

    private static Paragraph body(String text, float spacingBefore) {
        Paragraph p = new Paragraph(14, text, font(REGULAR, 9.5f, INK));
        p.setSpacingBefore(spacingBefore);
        return p;
    }

    private static Paragraph centered(String text, Font font, float leading, float spacingBefore) {
        Paragraph p = new Paragraph(leading, text, font);
        p.setAlignment(Element.ALIGN_CENTER);
        p.setSpacingBefore(spacingBefore);
        return p;
    }

    private static PdfPTable together(PdfPCell cell) {
        PdfPTable block = new PdfPTable(1);
        block.setWidthPercentage(100);
        block.setKeepTogether(true);
        block.addCell(cell);
        return block;
    }

    private static PdfPCell cell(Phrase content) {
        PdfPCell c = content == null ? new PdfPCell() : new PdfPCell(content);
        c.setBorder(Rectangle.NO_BORDER);
        c.setPadding(0);
        return c;
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? "—" : value;
    }

    private static void line(PdfContentByte cb, float y, Color color, float width) {
        cb.saveState();
        cb.setColorStroke(color);
        cb.setLineWidth(width);
        cb.moveTo(MARGIN_X, y);
        cb.lineTo(PageSize.A4.getWidth() - MARGIN_X, y);
        cb.stroke();
        cb.restoreState();
    }

    private static Font font(BaseFont base, float size, Color color) {
        return new Font(base, size, Font.NORMAL, color);
    }

    private static BaseFont base(String name) {
        try {
            return BaseFont.createFont(name, BaseFont.IDENTITY_H, BaseFont.EMBEDDED, true, resource(name), null);
        } catch (DocumentException | IOException e) {
            throw new IllegalStateException("Police illisible : " + name, e);
        }
    }

    private static byte[] resource(String name) {
        try (InputStream in = PdfService.class.getResourceAsStream("/pdf/" + name)) {
            if (in == null) {
                throw new IllegalStateException("Ressource PDF absente : " + name);
            }
            return in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Ressource PDF illisible : " + name, e);
        }
    }

    /** Bandeau de couleur, rappel du titre dès la page 2, pied de page « Page x / y ». */
    private static final class PageFrame extends PdfPageEventHelper {
        private final Frame frame;
        private PdfTemplate total;

        PageFrame(Frame frame) {
            this.frame = frame;
        }

        @Override
        public void onOpenDocument(PdfWriter writer, Document document) {
            total = writer.getDirectContent().createTemplate(24, 10);
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfContentByte cb = writer.getDirectContent();
            float width = PageSize.A4.getWidth();
            float right = width - MARGIN_X;
            cb.saveState();
            cb.setColorFill(frame.band());
            cb.rectangle(0, PageSize.A4.getHeight() - 7, width, 7);
            cb.fill();
            cb.restoreState();
            if (writer.getPageNumber() > 1) {
                float y = PageSize.A4.getHeight() - 38;
                text(cb, Element.ALIGN_LEFT, "ENSA Khouribga", font(BOLD, 8, BLUE), MARGIN_X, y);
                String running = frame.running().length() > 70 ? frame.running().substring(0, 69) + "…" : frame.running();
                text(cb, Element.ALIGN_RIGHT, running, font(REGULAR, 8, MUTED), right, y);
                line(cb, y - 8, RULE, 0.7f);
            }
            float y = 34;
            line(cb, y + 13, RULE, 0.7f);
            text(cb, Element.ALIGN_LEFT, frame.footer(), font(BOLD, 7.5f, BLUE), MARGIN_X, y);
            text(cb, Element.ALIGN_CENTER, frame.note(), font(REGULAR, 7.5f, MUTED), width / 2, y);
            String page = "Page " + writer.getPageNumber() + " / ";
            float x = right - REGULAR.getWidthPoint(page, 7.5f) - 9;
            text(cb, Element.ALIGN_LEFT, page, font(REGULAR, 7.5f, MUTED), x, y);
            cb.addTemplate(total, right - 9, y);
        }

        @Override
        public void onCloseDocument(PdfWriter writer, Document document) {
            total.beginText();
            total.setFontAndSize(REGULAR, 7.5f);
            total.setColorFill(MUTED);
            total.setTextMatrix(0, 0);
            total.showText(String.valueOf(writer.getPageNumber() - 1));
            total.endText();
        }

        private static void text(PdfContentByte cb, int align, String value, Font font, float x, float y) {
            ColumnText.showTextAligned(cb, align, new Phrase(value, font), x, y, 0);
        }
    }
}
