package ma.ensa.stageensa.accounts;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import ma.ensa.stageensa.shared.Sql;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.security.Role;
import ma.ensa.stageensa.shared.time.SchoolTime;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Profil personnel (F1.5) : photo, téléphone, adresse universitaire et CIN pour chaque compte ; code Apogée,
 * compétences et liens pour les étudiants. Chaque requête porte sur le compte connecté, jamais sur un autre.
 */
@Service
public class ProfileService {

    private final AccountRepository accounts;
    private final StudentRepository students;
    private final JdbcTemplate jdbc;
    private final SchoolTime time;

    public ProfileService(AccountRepository accounts, StudentRepository students, JdbcTemplate jdbc, SchoolTime time) {
        this.accounts = accounts;
        this.students = students;
        this.jdbc = jdbc;
        this.time = time;
    }

    /** {@code photoVersion} est absent sans photo ; il change à chaque remplacement. */
    public record Profile(String phone, String universityEmail, String cin, String apogeeCode, Integer photoVersion) {
    }

    public Profile get(Actor actor) {
        return jdbc.query("""
                SELECT p.phone, p.university_email, p.cin, s.apogee_code, IF(p.photo IS NULL, NULL, p.photo_version)
                FROM account a LEFT JOIN account_profile p ON p.account_id = a.id
                LEFT JOIN student s ON s.account_id = a.id WHERE a.id = ?""",
                rs -> rs.next() ? new Profile(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getObject(5) == null ? null : rs.getInt(5)) : null, actor.id());
    }

    @Transactional
    public void update(Actor actor, AccountDtos.ProfileUpdate r) {
        Account account = accounts.lockById(actor.id()).filter(Account::isActive)
                .orElseThrow(() -> BusinessException.notFound("Profil"));
        if (actor.role() == Role.ETUDIANT) {
            Student student = students.findById(actor.id()).orElseThrow(() -> BusinessException.notFound("Profil"));
            if (trimmed(r.fullName()) != null) {
                account.rename(r.fullName());
            }
            jdbc.update("UPDATE student SET phone = NULL WHERE account_id = ? AND phone IS NOT NULL", actor.id());
            student.updateProfile(trimmed(r.skills()), trimmed(r.links()), trimmed(r.apogeeCode()));
            try {
                students.saveAndFlush(student);
            } catch (DataIntegrityViolationException e) {
                throw new BusinessException(HttpStatus.CONFLICT, "APOGEE_TAKEN",
                        "Ce code Apogée est déjà utilisé par un autre compte.",
                        List.of(new BusinessException.FieldError("apogeeCode", "Code déjà utilisé.")), Map.of());
            }
        } else {
            refuse("fullName", r.fullName(), "Le nom de ce compte est géré par la coordination.");
            refuse("apogeeCode", r.apogeeCode(), "Le code Apogée concerne uniquement les étudiants.");
            refuse("skills", r.skills(), "Les compétences concernent uniquement les étudiants.");
            refuse("links", r.links(), "Les liens concernent uniquement les étudiants.");
        }
        String cin = trimmed(r.cin());
        jdbc.update("""
                INSERT INTO account_profile (account_id, phone, university_email, cin, updated_at) VALUES (?, ?, ?, ?, ?) AS v
                ON DUPLICATE KEY UPDATE phone = v.phone, university_email = v.university_email, cin = v.cin,
                  updated_at = v.updated_at""", actor.id(), trimmed(r.phone()), trimmed(r.universityEmail()),
                cin == null ? null : cin.replace(" ", "").toUpperCase(Locale.ROOT), Sql.utc(time.now()));
    }

    @Transactional
    public void storePhoto(Actor actor, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw BusinessException.invalidField("file", "Choisissez une photo.");
        }
        if (file.getSize() > ProfilePhoto.MAX_BYTES) {
            throw new BusinessException(HttpStatus.PAYLOAD_TOO_LARGE, "IMAGE_TOO_LARGE",
                    "La photo dépasse la taille autorisée (2 Mo).",
                    List.of(new BusinessException.FieldError("file", "2 Mo au maximum.")), Map.of());
        }
        byte[] photo;
        try {
            photo = ProfilePhoto.normalize(file.getBytes());
        } catch (IOException e) {
            throw BusinessException.invalidField("file", "Lecture du fichier impossible.");
        }
        jdbc.update("""
                INSERT INTO account_profile (account_id, photo, photo_version, updated_at) VALUES (?, ?, 1, ?) AS v
                ON DUPLICATE KEY UPDATE photo = v.photo, photo_version = account_profile.photo_version + 1,
                  updated_at = v.updated_at""", actor.id(), photo, Sql.utc(time.now()));
    }

    @Transactional
    public void deletePhoto(Actor actor) {
        jdbc.update("UPDATE account_profile SET photo = NULL, updated_at = ? WHERE account_id = ?",
                Sql.utc(time.now()), actor.id());
    }

    public byte[] photo(Actor actor) {
        List<byte[]> found = jdbc.query(
                "SELECT photo FROM account_profile WHERE account_id = ? AND photo IS NOT NULL",
                (rs, i) -> rs.getBytes(1), actor.id());
        if (found.isEmpty()) {
            throw BusinessException.notFound("Photo");
        }
        return found.get(0);
    }

    private static void refuse(String field, String value, String message) {
        if (trimmed(value) != null) {
            throw BusinessException.invalidField(field, message);
        }
    }

    private static String trimmed(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
