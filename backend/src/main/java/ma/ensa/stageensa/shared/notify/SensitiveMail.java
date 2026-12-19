package ma.ensa.stageensa.shared.notify;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Enveloppe privée de la file SMTP. L'adresse et l'identifiant empêchent une substitution entre lignes. */
public final class SensitiveMail {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int NONCE_BYTES = 12;

    private SensitiveMail() {
    }

    public static void requireKey(String encoded) {
        try {
            if (encoded != null && Base64.getDecoder().decode(encoded).length == 32) {
                return;
            }
        } catch (IllegalArgumentException invalidBase64) {
            // Ne propager ni la valeur de configuration, ni la cause du décodeur.
        }
        throw new IllegalStateException("STAGEENSA_MAIL_KEY doit contenir 32 octets en Base64.");
    }

    public static String seal(String key, String address, long id, String body) {
        byte[] nonce = new byte[NONCE_BYTES];
        RANDOM.nextBytes(nonce);
        byte[] data = crypt(Cipher.ENCRYPT_MODE, key, address, id, nonce, body.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(ByteBuffer.allocate(nonce.length + data.length)
                .put(nonce).put(data).array());
    }

    static String open(String key, String address, long id, String sealed) {
        ByteBuffer bytes = ByteBuffer.wrap(Base64.getDecoder().decode(sealed));
        if (bytes.remaining() < NONCE_BYTES + 16) {
            throw new IllegalArgumentException("Enveloppe de courriel invalide.");
        }
        byte[] nonce = new byte[NONCE_BYTES];
        bytes.get(nonce);
        byte[] data = new byte[bytes.remaining()];
        bytes.get(data);
        return new String(crypt(Cipher.DECRYPT_MODE, key, address, id, nonce, data), StandardCharsets.UTF_8);
    }

    private static byte[] crypt(int mode, String key, String address, long id, byte[] nonce, byte[] data) {
        try {
            byte[] raw = Base64.getDecoder().decode(key);
            if (raw.length != 32) {
                throw new IllegalArgumentException();
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, new SecretKeySpec(raw, "AES"), new GCMParameterSpec(128, nonce));
            cipher.updateAAD((id + ":" + address).getBytes(StandardCharsets.UTF_8));
            return cipher.doFinal(data);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new IllegalStateException("Clé ou enveloppe de courriel invalide.");
        }
    }
}
