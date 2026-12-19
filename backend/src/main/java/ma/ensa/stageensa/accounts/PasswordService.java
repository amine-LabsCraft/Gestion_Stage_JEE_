package ma.ensa.stageensa.accounts;

import static ma.ensa.stageensa.accounts.TokenService.Purpose.INVITATION;
import static ma.ensa.stageensa.accounts.TokenService.Purpose.RESET;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import ma.ensa.stageensa.accounts.TokenService.Purpose;
import ma.ensa.stageensa.shared.Sql;
import ma.ensa.stageensa.shared.audit.AuditService;
import ma.ensa.stageensa.shared.config.AppProperties;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.notify.SensitiveMail;
import ma.ensa.stageensa.shared.security.AccountPrincipal;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.security.EmailNormalizer;
import ma.ensa.stageensa.shared.security.Role;
import ma.ensa.stageensa.shared.time.SchoolTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class PasswordService {
    private final TokenService tokens;
    private final PasswordPolicy policy;
    private final PasswordEncoder encoder;
    private final JdbcTemplate jdbc;
    private final SchoolTime time;
    private final AuditService audit;
    private final AppProperties properties;
    private final Scopes scopes;

    public PasswordService(TokenService tokens, PasswordPolicy policy, PasswordEncoder encoder, JdbcTemplate jdbc,
                           SchoolTime time, AuditService audit, AppProperties properties, Scopes scopes) {
        SensitiveMail.requireKey(properties.mail().key());
        this.tokens = tokens;
        this.policy = policy;
        this.encoder = encoder;
        this.jdbc = jdbc;
        this.time = time;
        this.audit = audit;
        this.properties = properties;
        this.scopes = scopes;
    }

    public record Link(Purpose purpose, String maskedEmail) {
    }

    private record Target(long id, String email, Purpose purpose) {
    }

    public record Changed(long accountId, int version) {
    }

    void invite(Actor actor, long accountId) {
        send(actor, accountId, INVITATION);
    }

    public void resendTeacher(Actor actor, long id) {
        actor.require(Role.COORDINATEUR);
        // Seule la première invitation établit le créateur. Les renvois ne transmettent aucun droit.
        var allowed = jdbc.queryForList("""
                SELECT a.id FROM account a JOIN teacher t ON t.account_id = a.id
                JOIN account_token first_link ON first_link.id = (
                    SELECT MIN(x.id) FROM account_token x WHERE x.account_id = a.id AND x.purpose = 'INVITATION')
                JOIN coordinator_program origin ON origin.account_id = first_link.created_by
                JOIN coordinator_program caller ON caller.program_id = origin.program_id
                WHERE a.id = ? AND caller.account_id = ? AND a.role = 'ENSEIGNANT'
                  AND a.active = 1 AND a.password_changed_at IS NULL FOR UPDATE""", Long.class, id, actor.id());
        if (allowed.isEmpty()) {
            throw BusinessException.notFound("Invitation");
        }
        invite(actor, id);
    }

    public void resendTutor(Actor actor, long id) {
        var manager = scopes.requireManager(actor);
        var allowed = jdbc.queryForList("""
                SELECT a.id FROM account a JOIN company_member m ON m.account_id = a.id
                JOIN company_member caller ON caller.company_id = m.company_id
                WHERE a.id = ? AND m.company_id = ? AND m.is_manager = 0
                  AND caller.account_id = ? AND caller.is_manager = 1 AND a.active = 1
                  AND a.password_changed_at IS NULL AND EXISTS (
                      SELECT 1 FROM account_token t WHERE t.account_id = a.id AND t.purpose = 'INVITATION')
                FOR UPDATE""", Long.class, id, manager.companyId(), actor.id());
        if (allowed.isEmpty()) {
            throw BusinessException.notFound("Invitation");
        }
        invite(actor, id);
    }

    public void forgot(String email) {
        var ids = jdbc.queryForList("SELECT id FROM account WHERE email_normalized = ? AND active = 1 FOR UPDATE",
                Long.class, EmailNormalizer.normalize(email));
        if (ids.isEmpty()) {
            return;
        }
        long id = ids.getFirst();
        int count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM account_token WHERE account_id = ? AND purpose = 'RESET'
                AND created_at > ?""", Integer.class, id, Sql.utc(time.now().minus(Duration.ofHours(1))));
        if (count < 3) {
            send(Actor.system(), id, RESET);
        }
    }

    private void send(Actor actor, long accountId, Purpose purpose) {
        boolean invitation = purpose == INVITATION;
        String token = invitation ? tokens.issue(accountId, purpose, actor.id()) : tokens.issue(accountId, purpose);
        long id = jdbc.queryForObject("SELECT id FROM account_token WHERE account_id = ? AND token_hash = ?",
                Long.class, accountId, TokenService.digest(token));
        String email = jdbc.queryForObject("SELECT email FROM account WHERE id = ?", String.class, accountId);
        String title = invitation ? "Définir mon mot de passe" : "Réinitialiser mon mot de passe";
        var mail = properties.mail();
        String body = title + " sur StageENSA\n\n" + mail.appUrl() + "/mot-de-passe#jeton=" + token
                + "\n\nCe lien est valable " + (invitation ? "72 heures." : "60 minutes.")
                + " Ne le partagez pas.";
        var now = Sql.utc(time.now());
        jdbc.update("""
                INSERT INTO mail_outbox (`sensitive`, account_token_id, recipient_email, subject, body, status,
                                         next_attempt_at, created_at) VALUES (1, ?, ?, ?, ?, 'EN_ATTENTE', ?, ?)""",
                id, email, title, SensitiveMail.seal(mail.key(), email, id, body), now, now);
        record(actor, accountId, invitation ? "PASSWORD_INVITATION_SENT" : "PASSWORD_RESET_REQUESTED");
    }

    private Target find(String token) {
        String hash = TokenService.digest(token);
        return jdbc.query("""
                SELECT a.id, a.email, t.purpose, t.token_hash
                FROM account_token t JOIN account a ON a.id = t.account_id
                WHERE t.token_hash = ? AND t.expires_at > ? AND t.used_at IS NULL AND a.active = 1""",
                (rs, i) -> {
                    if (!MessageDigest.isEqual(hash.getBytes(StandardCharsets.US_ASCII),
                            rs.getString("token_hash").getBytes(StandardCharsets.US_ASCII))) {
                        throw TokenService.invalid();
                    }
                    return new Target(rs.getLong(1), rs.getString(2), Purpose.valueOf(rs.getString(3)));
                }, hash, Sql.utc(time.now())).stream().findFirst().orElseThrow(TokenService::invalid);
    }

    public Link check(String token) {
        var target = find(token);
        String email = target.email();
        return new Link(target.purpose(), email.substring(0, 1) + "***@" + email.substring(email.indexOf('@') + 1));
    }

    public Changed set(String token, String password) {
        var target = find(token);
        var locked = jdbc.queryForList("SELECT email, full_name FROM account WHERE id = ? AND active = 1 FOR UPDATE",
                target.id());
        if (locked.isEmpty()) {
            throw TokenService.invalid();
        }
        tokens.consume(token, target.purpose());
        validate(password, locked.getFirst());
        return replace(Actor.system(), target.id(), password,
                target.purpose() == INVITATION ? "PASSWORD_SET" : "PASSWORD_RESET");
    }

    public Changed change(AccountPrincipal principal, String current, String password) {
        var locked = jdbc.queryForList("""
                SELECT email, full_name, password_hash FROM account
                WHERE id = ? AND active = 1 AND credentials_version = ?
                FOR UPDATE""", principal.id(), principal.version());
        if (locked.isEmpty() || current == null
                || !encoder.matches(current, (String) locked.getFirst().get("password_hash"))) {
            throw BusinessException.badRequest("CURRENT_PASSWORD_INVALID", "Le mot de passe actuel est incorrect.");
        }
        validate(password, locked.getFirst());
        return replace(principal.toActor(), principal.id(), password, "PASSWORD_CHANGED");
    }

    private void validate(String password, java.util.Map<String, Object> locked) {
        policy.validate(password, (String) locked.get("email"), (String) locked.get("full_name"));
    }

    private Changed replace(Actor actor, long id, String password, String action) {
        jdbc.update("""
                UPDATE account SET password_hash = ?, credentials_version = credentials_version + 1,
                password_changed_at = ? WHERE id = ?""", encoder.encode(password), Sql.utc(time.now()), id);
        tokens.revoke(id, null);
        record(actor, id, action);
        return new Changed(id, jdbc.queryForObject("SELECT credentials_version FROM account WHERE id = ?",
                Integer.class, id));
    }

    private void record(Actor actor, long id, String action) {
        audit.record(actor, action, "COMPTE", id, null, null, null, null);
    }
}
