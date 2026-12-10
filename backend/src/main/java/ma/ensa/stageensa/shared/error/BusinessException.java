package ma.ensa.stageensa.shared.error;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;

/** Erreur métier avec un code stable exposé dans application/problem+json. */
public class BusinessException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final List<FieldError> fieldErrors;
    private final Map<String, Object> details;

    public BusinessException(HttpStatus status, String code, String message) {
        this(status, code, message, List.of(), Map.of());
    }

    public BusinessException(HttpStatus status, String code, String message, List<FieldError> fieldErrors,
                             Map<String, Object> details) {
        super(message);
        this.status = status;
        this.code = code;
        this.fieldErrors = fieldErrors;
        this.details = details;
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }

    public List<FieldError> fieldErrors() {
        return fieldErrors;
    }

    public Map<String, Object> details() {
        return details;
    }

    public record FieldError(String field, String message) {
    }

    public static BusinessException conflict(String code, String message) {
        return new BusinessException(HttpStatus.CONFLICT, code, message);
    }

    public static BusinessException conflict(String code, String message, Map<String, Object> details) {
        return new BusinessException(HttpStatus.CONFLICT, code, message, List.of(), details);
    }

    public static BusinessException badRequest(String code, String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, code, message);
    }

    public static BusinessException invalidField(String field, String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message,
                List.of(new FieldError(field, message)), Map.of());
    }

    public static BusinessException notFound(String what) {
        return new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", what + " introuvable.");
    }

    public static BusinessException forbidden(String message) {
        return new BusinessException(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }
}
