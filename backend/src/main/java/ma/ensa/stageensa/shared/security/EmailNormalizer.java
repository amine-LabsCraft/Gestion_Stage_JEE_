package ma.ensa.stageensa.shared.security;

import java.text.Normalizer;
import java.util.Locale;

/** Normalisation unique de l'adresse e-mail avant contrôle d'unicité (RG1). */
public final class EmailNormalizer {

    private EmailNormalizer() {
    }

    public static String normalize(String email) {
        if (email == null) {
            return null;
        }
        return Normalizer.normalize(email.trim(), Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    }
}
