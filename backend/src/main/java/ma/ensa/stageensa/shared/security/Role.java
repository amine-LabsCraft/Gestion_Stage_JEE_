package ma.ensa.stageensa.shared.security;

/** Rôle unique d'un compte (RG2). */
public enum Role {
    ETUDIANT, ENTREPRISE, ENSEIGNANT, COORDINATEUR;

    public String authority() {
        return "ROLE_" + name();
    }
}
