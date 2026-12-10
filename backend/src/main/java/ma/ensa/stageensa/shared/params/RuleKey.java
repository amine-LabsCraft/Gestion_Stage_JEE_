package ma.ensa.stageensa.shared.params;

/** Paramètres numériques des règles (RG46), avec bornes de saisie et libellé. */
public enum RuleKey {
    INITIATION_MIN("offer.duration.STAGE_INITIATION.min", 1, 12, "Durée minimale du stage d'initiation (mois)"),
    INITIATION_MAX("offer.duration.STAGE_INITIATION.max", 1, 12, "Durée maximale du stage d'initiation (mois)"),
    ETE_MIN("offer.duration.STAGE_ETE.min", 1, 12, "Durée minimale du stage d'été (mois)"),
    ETE_MAX("offer.duration.STAGE_ETE.max", 1, 12, "Durée maximale du stage d'été (mois)"),
    PFE_MIN("offer.duration.PFE.min", 1, 12, "Durée minimale du PFE (mois)"),
    PFE_MAX("offer.duration.PFE.max", 1, 12, "Durée maximale du PFE (mois)"),
    MAX_ACTIVE_APPLICATIONS("application.maxActive", 1, 50, "Candidatures actives simultanées par étudiant"),
    CONFIRMATION_DAYS("application.confirmationDays", 1, 60, "Délai de confirmation après acceptation (jours)"),
    SIGNATURE_ALERT_DAYS("agreement.signatureAlertDays", 1, 60, "Alerte convention non signée avant le début (jours)"),
    MAX_SUPERVISED("supervision.maxStudents", 1, 50, "Étudiants encadrés par enseignant et par année"),
    REPORT_INTERVAL_DAYS("report.intervalDays", 1, 90, "Intervalle maximal entre deux rapports (jours)"),
    REPORT_GRACE_DAYS("report.graceDays", 0, 90, "Dépôt possible après la fin du stage (jours)"),
    JURY_SIZE("defense.jurySize", 3, 3, "Nombre d'enseignants du jury"),
    SLOT_MINUTES("defense.slotMinutes", 15, 240, "Durée d'un créneau de soutenance (minutes)"),
    FINAL_REPORT_MAX_MB("finalReport.maxMb", 1, 25, "Taille maximale du rapport final (Mo)"),
    GRADE_MAX("grade.max", 20, 20, "Barème des notes"),
    JURY_WEIGHT("grade.juryWeight", 0, 100, "Pondération de la moyenne du jury (%)"),
    TUTOR_WEIGHT("grade.tutorWeight", 0, 100, "Pondération de l'évaluation du tuteur (%)"),
    PASS_THRESHOLD("grade.pass", 0, 20, "Seuil d'admission"),
    ASSEZ_BIEN_THRESHOLD("grade.assezBien", 0, 20, "Seuil de la mention assez bien"),
    BIEN_THRESHOLD("grade.bien", 0, 20, "Seuil de la mention bien"),
    TRES_BIEN_THRESHOLD("grade.tresBien", 0, 20, "Seuil de la mention très bien");

    private final String key;
    private final int min;
    private final int max;
    private final String label;

    RuleKey(String key, int min, int max, String label) {
        this.key = key;
        this.min = min;
        this.max = max;
        this.label = label;
    }

    public String key() {
        return key;
    }

    public int min() {
        return min;
    }

    public int max() {
        return max;
    }

    public String label() {
        return label;
    }

    public static RuleKey fromKey(String key) {
        for (RuleKey k : values()) {
            if (k.key.equals(key)) {
                return k;
            }
        }
        return null;
    }
}
