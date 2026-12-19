package ma.ensa.stageensa.accounts;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.security.EmailNormalizer;
import me.gosimple.nbvcxz.Nbvcxz;
import org.springframework.stereotype.Component;

@Component
public class PasswordPolicy {
    private final Nbvcxz estimator;

    public PasswordPolicy() {
        this(new Nbvcxz());
    }

    PasswordPolicy(Nbvcxz estimator) {
        this.estimator = estimator;
    }

    public void validate(String password, String email, String name) {
        if (password == null || password.codePointCount(0, password.length()) < 12) {
            throw BusinessException.badRequest("PASSWORD_TOO_SHORT", "Utilisez au moins 12 caractères.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw BusinessException.badRequest("PASSWORD_TOO_LONG", "Maximum 72 octets en UTF-8.");
        }
        byte[] normalized = bytes(password);
        boolean matchesEmail = MessageDigest.isEqual(normalized, bytes(email));
        boolean matchesName = MessageDigest.isEqual(normalized, bytes(name));
        if (matchesEmail || matchesName) {
            throw BusinessException.badRequest("PASSWORD_PERSONAL", "Évitez votre nom et votre adresse e-mail.");
        }
        if (estimator.estimate(password).getBasicScore() < 3) {
            throw BusinessException.badRequest("PASSWORD_TOO_WEAK", "Choisissez une phrase plus difficile à deviner.");
        }
    }

    private byte[] bytes(String value) {
        return EmailNormalizer.normalize(value).getBytes(StandardCharsets.UTF_8);
    }
}
