package ma.ensa.stageensa.shared.files;

import java.nio.charset.StandardCharsets;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.security.AccountPrincipal;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/documents")
public class DocumentController {

    private final DocumentService documents;
    private final DocumentAccess access;

    public DocumentController(DocumentService documents, DocumentAccess access) {
        this.documents = documents;
        this.access = access;
    }

    /** Téléchargement protégé : autorisation recalculée, nom reconstruit, 404 hors périmètre. */
    @GetMapping("/{id}")
    public ResponseEntity<byte[]> download(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long id) {
        if (!access.canRead(principal.toActor(), id)) {
            throw BusinessException.notFound("Document");
        }
        DocumentService.DocumentMeta meta = documents.meta(id);
        byte[] content = documents.content(id);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(meta.filename(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(content);
    }
}
