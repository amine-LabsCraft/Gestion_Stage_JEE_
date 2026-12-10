package ma.ensa.stageensa.internships;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.Map;
import ma.ensa.stageensa.accounts.AccountDtos;
import ma.ensa.stageensa.agreements.AgreementQueries;
import ma.ensa.stageensa.shared.security.AccountPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Module 5 et F6.1 : affectation, rapports, commentaires, évaluation et rapport final (ressource stage = convention). */
@RestController
@RequestMapping("/api/v1/internships/{id}")
public class InternshipControllers {

    private final SupervisionService supervisions;
    private final InternshipService service;
    private final AgreementQueries queries;

    public InternshipControllers(SupervisionService supervisions, InternshipService service, AgreementQueries queries) {
        this.supervisions = supervisions;
        this.service = service;
        this.queries = queries;
    }

    public record SupervisionRequest(@NotNull(message = "Enseignant obligatoire.") Long teacherId) {
    }

    public record CommentRequest(@Size(max = 4000) String body) {
    }

    public record EvaluationRequest(@NotNull Map<Long, BigDecimal> scores, @Size(max = 2000) String comment) {
    }

    @PutMapping("/supervision")
    public AgreementQueries.AgreementDetail assign(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id,
                                                   @Valid @RequestBody SupervisionRequest body) {
        supervisions.assign(p.toActor(), id, body.teacherId());
        return queries.detail(p.toActor(), id);
    }

    @PostMapping(value = "/reports", consumes = "multipart/form-data")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountDtos.IdResponse report(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id,
                                         @RequestParam String title, @RequestPart("file") MultipartFile file) {
        return new AccountDtos.IdResponse(service.uploadReport(p.toActor(), id, title, file));
    }

    @PostMapping("/reports/{reportId}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountDtos.IdResponse comment(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id,
                                          @PathVariable long reportId, @Valid @RequestBody CommentRequest body) {
        return new AccountDtos.IdResponse(service.comment(p.toActor(), id, reportId, body.body()));
    }

    @PostMapping("/evaluation")
    public AgreementQueries.AgreementDetail evaluate(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id,
                                                     @Valid @RequestBody EvaluationRequest body) {
        service.evaluate(p.toActor(), id, body.scores(), body.comment());
        return queries.detail(p.toActor(), id);
    }

    @PostMapping(value = "/final-report", consumes = "multipart/form-data")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountDtos.IdResponse finalReport(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id,
                                              @RequestParam(required = false) String title,
                                              @RequestPart("file") MultipartFile file) {
        return new AccountDtos.IdResponse(service.uploadFinalReport(p.toActor(), id, title, file));
    }
}
