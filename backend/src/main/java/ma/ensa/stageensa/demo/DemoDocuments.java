package ma.ensa.stageensa.demo;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import ma.ensa.stageensa.shared.pdf.PdfService;
import ma.ensa.stageensa.shared.pdf.PdfService.Entry;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.time.SchoolTime;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Pièces fictives du jeu de démonstration : CV, lettre, rapports. Chaque page porte la mention « fictif ». */
@Component
@Profile("demo")
class DemoDocuments {

    private static final String NOTE = "Document fictif de démonstration";

    private final PdfService pdf;
    private final JdbcTemplate jdbc;
    private final SchoolTime time;

    DemoDocuments(PdfService pdf, JdbcTemplate jdbc, SchoolTime time) {
        this.pdf = pdf;
        this.jdbc = jdbc;
        this.time = time;
    }

    /** Domaine de la filière : projets, compétences et outils cités dans les pièces. */
    private record Field(String project, String work, String skills, String tools) {
    }

    private static Field field(String code) {
        return switch (code) {
            case "IID" -> new Field("Détection d'anomalies de capteurs",
                    "Comparaison de deux méthodes de repérage des valeurs manquantes sur une série horaire.",
                    "Python, SQL, statistique", "pandas, MySQL, Power BI");
            case "GI" -> new Field("Suivi des demandes de maintenance",
                    "API Spring Boot et interface React pour classer les demandes par priorité.",
                    "Java, TypeScript, SQL", "Spring Boot, React, Git");
            case "RST" -> new Field("Supervision d'un réseau de laboratoire",
                    "Collecte de mesures SNMP et alerte en cas de perte de lien.",
                    "Réseaux IP, Python, Linux", "Wireshark, GNS3, Grafana");
            default -> new Field("Commande d'un moteur à courant continu",
                    "Modélisation, réglage du correcteur et essais sur maquette.",
                    "Automatique, électronique, C", "MATLAB, STM32, KiCad");
        };
    }

    private record Studies(String code, String label, int level, int firstYear) {
    }

    private Studies profile(Actor student) {
        return jdbc.queryForObject("""
                SELECT p.code, p.label, e.level, y.first_year FROM enrollment e JOIN program p ON p.id = e.program_id
                JOIN academic_year y ON y.id = e.year_id WHERE e.student_id = ? ORDER BY y.first_year DESC LIMIT 1""",
                (rs, i) -> new Studies(rs.getString(1), rs.getString(2), rs.getInt(3), rs.getInt(4)), student.id());
    }

    private static PdfService.Person person(Actor student, Studies p) {
        return new PdfService.Person(student.name(), "Cycle ingénieur · " + p.label(),
                List.of("Khouribga, Maroc", student.email()));
    }

    DemoFile cv(String field, Actor student) {
        Studies p = profile(student);
        Field f = field(p.code());
        int engineering = p.firstYear() - (p.level() - 3);
        List<PdfService.Block> blocks = List.of(
                new Entry("Formation", "ENSA Khouribga · Cycle ingénieur", engineering + " – " + (engineering + 3),
                        "Filière " + p.label() + ", " + p.level() + "e année", List.of()),
                new Entry(null, "ENSA Khouribga · Cycle préparatoire intégré", (engineering - 2) + " – " + engineering,
                        null, List.of()),
                new Entry("Expérience", "Stage d'initiation · Atelier Horizon", "Juillet " + (engineering),
                        "Service méthodes, Khouribga", List.of(
                        "Inventaire des fiches de suivi utilisées par l'atelier.",
                        "Regroupement des relevés mensuels dans un tableau commun.",
                        "Rédaction d'une procédure de mise à jour pour l'équipe.")),
                new Entry("Projets académiques", f.project(), String.valueOf(p.firstYear()), f.work(), List.of()),
                new Entry(null, "Gestion d'une bibliothèque", String.valueOf(p.firstYear() - 1),
                        "Projet en binôme : modèle de données, écrans de prêt et tests.", List.of()),
                new PdfService.Fields("Compétences et langues", rows("Compétences", f.skills(), "Outils", f.tools(),
                        "Langues", "Arabe, français et anglais")));
        return file(field, "CV " + student.name(), pdf.cv(person(student, p),
                "Je recherche un stage dans la filière " + p.label() + ", avec un sujet concret à mener de l'analyse "
                        + "du besoin jusqu'à la restitution à l'équipe.", blocks, NOTE));
    }

    DemoFile letter(Actor student, long offerId) {
        Studies p = profile(student);
        Field f = field(p.code());
        Map<String, Object> o = jdbc.queryForMap("""
                SELECT o.title, c.name, c.city FROM offer o JOIN company c ON c.id = o.company_id WHERE o.id = ?""", offerId);
        List<String> text = List.of("Madame, Monsieur,",
                "Je vous adresse ma candidature pour le stage « " + o.get("title") + " » proposé par " + o.get("name")
                        + ". Je suis en " + p.level() + "e année du cycle ingénieur à l'ENSA Khouribga, filière "
                        + p.label() + ".",
                "Pendant mon projet « " + f.project() + " », j'ai travaillé sur un sujet proche. "
                        + f.work() + " J'y ai appris à vérifier mes données avant de tirer une conclusion et à "
                        + "documenter chaque choix pour le reste de l'équipe.",
                "Dans votre entreprise, je commencerais par comprendre les contraintes des personnes qui utiliseront le "
                        + "résultat. Je proposerais ensuite une première version limitée, à tester avec elles sur des cas connus.",
                "Je me tiens à votre disposition pour un entretien.",
                "Je vous prie d'agréer, Madame, Monsieur, mes salutations distinguées.");
        return file("letter", "Lettre de motivation " + student.name(), pdf.letter(new PdfService.Letter(
                person(student, p), List.of(String.valueOf(o.get("name")), "Service des ressources humaines",
                o.get("city") + ", Maroc"), "Khouribga, le " + PdfService.longDate(today()),
                "Candidature : " + o.get("title"), text), NOTE));
    }

    private record Stage(String reference, String subject, String company, String tutor, String teacher, String year) {
    }

    private Stage stage(long agreementId) {
        return jdbc.queryForObject("""
                SELECT g.reference, COALESCE(g.subject, o.title), c.name, t.full_name, y.label,
                       (SELECT a.full_name FROM supervision s JOIN account a ON a.id = s.teacher_id
                        WHERE s.agreement_id = g.id AND s.ended_at IS NULL LIMIT 1)
                FROM agreement g JOIN application ap ON ap.id = g.application_id JOIN offer o ON o.id = ap.offer_id
                JOIN company c ON c.id = g.company_id JOIN academic_year y ON y.id = g.year_id
                LEFT JOIN account t ON t.id = g.tutor_account_id WHERE g.id = ?""",
                (rs, i) -> new Stage(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getString(6), rs.getString(5)), agreementId);
    }

    DemoFile progress(Actor student, long agreementId, int number) {
        Stage s = stage(agreementId);
        LocalDate to = today();
        List<PdfService.Block> blocks = List.of(
                new PdfService.Highlight(null, rows("Période", "Au " + PdfService.longDate(to), "Encadrement", s.teacher(),
                        "Tuteur en entreprise", s.tutor()), false),
                new PdfService.Note("Objectif de la période", number == 1
                        ? "Comprendre l'existant et fixer avec le tuteur le périmètre de la première version."
                        : "Compléter la version précédente et la vérifier sur des cas fournis par l'équipe."),
                new PdfService.Grid("Travaux et résultats", List.of("Travail", "Résultat vérifiable", "État"),
                        new float[] {27, 53, 20}, List.of(
                        List.of(number == 1 ? "Étude de l'existant" : "Corrections", number == 1
                                ? "Compte rendu relu par le tuteur." : "Remarques du dépôt précédent traitées.", "Terminé"),
                        List.of("Réalisation", "Version " + number + " présentée à l'équipe.", "Terminé"),
                        List.of("Vérification", "Cas de test décrits, exécution en cours.", "En cours")), false),
                new PdfService.Note("Point à arbitrer", "Deux sources donnent des valeurs différentes pour une même "
                        + "mesure. Je propose de garder la source de production et de signaler l'écart dans le rapport."),
                new PdfService.Steps("Prochaine période", List.of("Faire valider la source retenue par le tuteur.",
                        "Terminer les cas de test et corriger les écarts.", "Préparer une démonstration pour l'équipe.")));
        String heading = "Rapport d'avancement n° " + number;
        return file("file", "Rapport " + number + " " + student.name(), pdf.report(new PdfService.Report(heading,
                student.name() + "   ·   " + s.company() + "   ·   " + s.subject(), "Convention", s.reference(),
                List.of("Année universitaire " + s.year(), NOTE), blocks, null, List.of())));
    }

    DemoFile finalReport(Actor student, long agreementId) {
        Stage s = stage(agreementId);
        Studies p = profile(student);
        Map<String, String> supervisors = new LinkedHashMap<>();
        if (s.teacher() != null) {
            supervisors.put(s.teacher(), "ENSA Khouribga");
        }
        if (s.tutor() != null) {
            supervisors.put(s.tutor(), s.company());
        }
        List<PdfService.Block> blocks = List.of(
                new PdfService.Note("Résumé", "Ce rapport fictif présente le stage effectué chez " + s.company()
                        + " sur le sujet « " + s.subject() + " ». Il sert à illustrer le dépôt du rapport final dans StageENSA."),
                new PdfService.Note("1. Contexte et besoin", "L'équipe suivait son activité dans plusieurs fichiers. "
                        + "Le stage devait réunir ces informations et les rendre consultables sans ressaisie."),
                new PdfService.Steps("2. Démarche", List.of("Entretiens avec les personnes concernées et étude des fichiers.",
                        "Modèle de données et première version limitée à un seul service.",
                        "Essais avec l'équipe, corrections puis documentation.")),
                new PdfService.Grid("3. Résultats", List.of("Attendu", "Constat à la fin du stage", "État"),
                        new float[] {30, 50, 20}, List.of(List.of("Données réunies", "Une seule source pour l'équipe.", "Atteint"),
                        List.of("Consultation", "Écran utilisé pendant deux réunions de suivi.", "Atteint"),
                        List.of("Export automatique", "Spécifié, non développé.", "Reporté")), false),
                new PdfService.Note("4. Bilan", "La solution répond au besoin de suivi. L'export automatique reste à "
                        + "réaliser ; sa spécification a été remise au tuteur."));
        return file("file", "Rapport final " + student.name(), pdf.coveredReport(new PdfService.Cover("Rapport de stage",
                s.subject(), "Stage effectué chez " + s.company(), "Filière " + p.label(),
                Map.of(student.name().toUpperCase(Locale.FRENCH), p.level() + "e année · " + p.code()), supervisors,
                s.year()), blocks, NOTE));
    }

    /** Exemplaire signé : rappel de la référence, sans imiter de signature. */
    DemoFile signed(Actor student, long agreementId) {
        Stage s = stage(agreementId);
        return file("file", "Convention signée " + student.name(), pdf.report(new PdfService.Report("Convention signée",
                s.subject(), "Convention", s.reference(), List.of("Année universitaire " + s.year(), NOTE),
                List.of(new PdfService.Fields("Dossier", rows("Stagiaire", student.name(), "Entreprise", s.company(),
                                "Tuteur", s.tutor())),
                        new PdfService.Note("Ce fichier remplace, pour la démonstration, l'exemplaire numérisé portant les "
                                + "signatures des trois parties.")), null, List.of())));
    }

    private LocalDate today() {
        return time.dateOf(time.now());
    }

    private static Map<String, String> rows(String... pairs) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put(pairs[i], pairs[i + 1]);
        }
        return map;
    }

    private static DemoFile file(String field, String title, byte[] bytes) {
        return new DemoFile(field, title.replaceAll("[^\\p{L}0-9 _-]", "") + ".pdf", bytes);
    }
}
