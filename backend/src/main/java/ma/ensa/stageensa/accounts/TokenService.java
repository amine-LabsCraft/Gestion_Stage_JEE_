package ma.ensa.stageensa.accounts;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import ma.ensa.stageensa.shared.Sql;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.time.SchoolTime;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class TokenService {
    public enum Purpose { INVITATION, RESET }

    private static final SecureRandom RANDOM = new SecureRandom();
    private final JdbcTemplate jdbc;
    private final SchoolTime time;

    public TokenService(JdbcTemplate jdbc, SchoolTime time) {
        this.jdbc = jdbc;
        this.time = time;
    }

    static String secret() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String digest(String raw) {
        if (raw == null || !raw.matches("[A-Za-z0-9_-]{43}")) {
            throw invalid();
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(raw.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    public String issue(long accountId, Purpose purpose) {
        return issue(accountId, purpose, null);
    }

    public String issue(long accountId, Purpose purpose, Long creator) {
        if (jdbc.queryForList("SELECT id FROM account WHERE id = ? AND active = 1 FOR UPDATE",
                Long.class, accountId).isEmpty()) {
            throw invalid();
        }
        revoke(accountId, purpose);
        String raw = secret();
        var now = time.now();
        Duration lifetime = purpose == Purpose.INVITATION ? Duration.ofHours(72) : Duration.ofMinutes(60);
        jdbc.update("""
                INSERT INTO account_token (account_id, purpose, token_hash, expires_at, created_at, created_by)
                VALUES (?, ?, ?, ?, ?, ?)""",
                accountId, purpose.name(), digest(raw), Sql.utc(now.plus(lifetime)), Sql.utc(now), creator);
        return raw;
    }

    public void revoke(long accountId, Purpose purpose) {
        String kind = purpose == null ? null : purpose.name();
        jdbc.update("""
                UPDATE account_token SET used_at = ? WHERE account_id = ? AND used_at IS NULL
                AND (purpose = ? OR ? IS NULL)""", Sql.utc(time.now()), accountId, kind, kind);
        jdbc.update("""
                UPDATE mail_outbox m JOIN account_token t ON t.id = m.account_token_id
                SET m.body = '[contenu sensible effacé]', m.status = 'ECHEC', m.last_error = 'Lien révoqué'
                WHERE t.account_id = ? AND t.used_at IS NOT NULL AND m.`sensitive` = 1 AND m.status <> 'ENVOYE'""",
                accountId);
    }

    public void consume(String token, Purpose purpose) {
        var now = Sql.utc(time.now());
        int updated = jdbc.update("""
                UPDATE account_token SET used_at = ? WHERE token_hash = ? AND purpose = ?
                AND used_at IS NULL AND expires_at > ?""", now, digest(token), purpose.name(), now);
        if (updated != 1) {
            throw invalid();
        }
    }

    static BusinessException invalid() {
        return new BusinessException(HttpStatus.GONE, "TOKEN_INVALID", "Ce lien est invalide ou a expiré.");
    }
}
