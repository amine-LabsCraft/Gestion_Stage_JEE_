package ma.ensa.stageensa.shared.error;

import java.util.List;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Requêtes refusées avant le service : champ invalide, corps illisible, fichier trop lourd, route inconnue.
 * L'ordre passe avant le gestionnaire de Spring Boot, qui répondrait en anglais et sans nommer les champs.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail validation(MethodArgumentNotValidException ex) {
        List<BusinessException.FieldError> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(f -> new BusinessException.FieldError(f.getField(), f.getDefaultMessage()))
                .toList();
        ProblemDetail pd = GlobalExceptionHandler.problem(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Certains champs sont invalides.");
        pd.setProperty("fieldErrors", errors);
        return pd;
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class, MissingServletRequestPartException.class})
    public ProblemDetail unreadable(Exception ex) {
        return GlobalExceptionHandler.problem(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Requête invalide ou incomplète.");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ProblemDetail tooLarge(MaxUploadSizeExceededException ex) {
        return GlobalExceptionHandler.problem(HttpStatus.PAYLOAD_TOO_LARGE, "DOCUMENT_TOO_LARGE", "Le fichier dépasse la taille autorisée.");
    }

    @ExceptionHandler({NoResourceFoundException.class})
    public ProblemDetail noResource(Exception ex) {
        return GlobalExceptionHandler.problem(HttpStatus.NOT_FOUND, "NOT_FOUND", "Ressource introuvable.");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ProblemDetail method(HttpRequestMethodNotSupportedException ex) {
        return GlobalExceptionHandler.problem(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "Méthode non prise en charge.");
    }
}
