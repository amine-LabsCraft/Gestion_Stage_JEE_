package ma.ensa.stageensa.shared.files;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import ma.ensa.stageensa.shared.Sql;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.time.SchoolTime;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Stockage privé des PDF : métadonnées et contenu séparés, contrôle du format réel et de la taille. */
@Service
public class DocumentService {

    public static final long DEFAULT_MAX_BYTES = 10L * 1024 * 1024;

    private final JdbcTemplate jdbc;
    private final SchoolTime time;

    public DocumentService(JdbcTemplate jdbc, SchoolTime time) {
        this.jdbc = jdbc;
        this.time = time;
    }

    public record DocumentMeta(long id, String kind, String filename, String contentType, long sizeBytes,
                               String sha256, Long ownerAccountId) {
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public long storeUpload(String kind, MultipartFile file, Long ownerId, long maxBytes, String field) {
        if (file == null || file.isEmpty()) {
            throw BusinessException.invalidField(field, "Un fichier PDF est requis.");
        }
        if (file.getSize() > maxBytes) {
            throw new BusinessException(HttpStatus.PAYLOAD_TOO_LARGE, "DOCUMENT_TOO_LARGE",
                    "Le fichier dépasse la taille autorisée (" + (maxBytes / (1024 * 1024)) + " Mo).");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw BusinessException.invalidField(field, "Lecture du fichier impossible.");
        }
        requirePdf(bytes, field);
        return store(kind, safeName(file.getOriginalFilename(), kind), bytes, ownerId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public long storeGenerated(String kind, String filename, byte[] bytes, Long ownerId) {
        return store(kind, filename, bytes, ownerId);
    }

    private long store(String kind, String filename, byte[] bytes, Long ownerId) {
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(con -> {
            var ps = con.prepareStatement("""
                    INSERT INTO document (kind, filename, content_type, size_bytes, sha256, owner_account_id, created_at)
                    VALUES (?, ?, 'application/pdf', ?, ?, ?, ?)""", new String[] {"id"});
            ps.setString(1, kind);
            ps.setString(2, filename);
            ps.setLong(3, bytes.length);
            ps.setString(4, sha256(bytes));
            ps.setObject(5, ownerId);
            ps.setObject(6, Sql.utc(time.now()));
            return ps;
        }, key);
        long id = key.getKey().longValue();
        jdbc.update("INSERT INTO document_content (document_id, content) VALUES (?, ?)", id, bytes);
        return id;
    }

    /** Vérifie la signature %PDF- puis l'analyse effective par PDFBox (415 PDF_REQUIRED sinon). */
    public static void requirePdf(byte[] bytes, String field) {
        boolean magic = bytes.length > 5 && bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F'
                && bytes[4] == '-';
        if (magic) {
            try (PDDocument doc = Loader.loadPDF(bytes)) {
                if (doc.getNumberOfPages() > 0) {
                    return;
                }
            } catch (IOException ignored) {
                // Fichier corrompu ou non PDF.
            }
        }
        throw new BusinessException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "PDF_REQUIRED",
                "Le fichier doit être un PDF valide.", List.of(new BusinessException.FieldError(field,
                "Le fichier doit être un PDF valide.")), java.util.Map.of());
    }

    public DocumentMeta meta(long id) {
        List<DocumentMeta> found = jdbc.query("""
                SELECT id, kind, filename, content_type, size_bytes, sha256, owner_account_id FROM document WHERE id = ?""",
                (rs, i) -> new DocumentMeta(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getLong(5), rs.getString(6), Sql.longOrNull(rs, "owner_account_id")), id);
        if (found.isEmpty()) {
            throw BusinessException.notFound("Document");
        }
        return found.get(0);
    }

    public byte[] content(long id) {
        List<byte[]> found = jdbc.query("SELECT content FROM document_content WHERE document_id = ?",
                (rs, i) -> rs.getBytes(1), id);
        if (found.isEmpty()) {
            throw BusinessException.notFound("Document");
        }
        return found.get(0);
    }

    static String safeName(String original, String kind) {
        String base = original == null ? kind.toLowerCase() : original.replaceAll("[\\\\/:*?\"<>|\\r\\n]", "_");
        if (base.isBlank()) {
            base = kind.toLowerCase();
        }
        if (base.length() > 150) {
            base = base.substring(0, 150);
        }
        return base.toLowerCase().endsWith(".pdf") ? base : base + ".pdf";
    }

    public static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
