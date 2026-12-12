package ma.ensa.stageensa.agreements;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import ma.ensa.stageensa.accounts.AccountDtos;
import ma.ensa.stageensa.shared.security.AccountPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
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

/** Module 4 : conventions (F4.1 à F4.4), avenants (RG29). Les contrôleurs convertissent et délèguent. */
@RestController
@RequestMapping("/api/v1/agreements")
public class AgreementControllers {

    private final AgreementService service;
    private final AgreementQueries queries;

    public AgreementControllers(AgreementService service, AgreementQueries queries) {
        this.service = service;
        this.queries = queries;
    }

    public record CompleteRequest(@NotNull(message = "Le tuteur est obligatoire.") Long tutorId,
                                  @Size(max = 300) String subject, @Size(max = 8000) String missions,
                                  boolean hasStipend, BigDecimal monthlyStipend) {
    }

    public record AmendmentRequest(@Size(max = 1000) String reason, LocalDate newEndDate,
                                   @Size(max = 300) String newSubject, @Size(max = 8000) String newMissions,
                                   Long newTutorId, BigDecimal newStipend) {
    }

    @GetMapping
    public List<AgreementQueries.AgreementRow> list(@AuthenticationPrincipal AccountPrincipal p,
                                                    @RequestParam(required = false) Long yearId,
                                                    @RequestParam(required = false) Long programId,
                                                    @RequestParam(required = false) String status,
                                                    @RequestParam(required = false) @Size(max = 100) String q) {
        return queries.list(p.toActor(), yearId, programId, status, q);
    }

    @GetMapping("/{id}")
    public AgreementQueries.AgreementDetail detail(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id) {
        return queries.detail(p.toActor(), id);
    }

    @PutMapping("/{id}")
    public AgreementQueries.AgreementDetail complete(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id,
                                                     @Valid @RequestBody CompleteRequest body) {
        service.complete(p.toActor(), id, body.tutorId(), body.subject(), body.missions(), body.hasStipend(),
                body.monthlyStipend());
        return queries.detail(p.toActor(), id);
    }

    @PostMapping("/{id}/submit")
    public AgreementQueries.AgreementDetail submit(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id) {
        service.submit(p.toActor(), id);
        return queries.detail(p.toActor(), id);
    }

    @PostMapping("/{id}/decision")
    public AgreementQueries.AgreementDetail decide(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id,
                                                   @Valid @RequestBody AccountDtos.Decision body) {
        service.decide(p.toActor(), id, body.approve(), body.reason());
        return queries.detail(p.toActor(), id);
    }

    @PostMapping(value = "/{id}/sign", consumes = "multipart/form-data")
    public AgreementQueries.AgreementDetail sign(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id,
                                                 @RequestPart("file") MultipartFile file) {
        service.sign(p.toActor(), id, file);
        return queries.detail(p.toActor(), id);
    }

    @PostMapping("/{id}/cancel")
    public AgreementQueries.AgreementDetail cancel(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id,
                                                   @Valid @RequestBody AccountDtos.Decision body) {
        service.cancel(p.toActor(), id, body.reason());
        return queries.detail(p.toActor(), id);
    }

    @PostMapping("/{id}/amendments")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountDtos.IdResponse amend(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id,
                                        @Valid @RequestBody AmendmentRequest body) {
        return new AccountDtos.IdResponse(service.requestAmendment(p.toActor(), id, new AgreementService.AmendmentInput(
                body.reason(), body.newEndDate(), body.newSubject(), body.newMissions(), body.newTutorId(),
                body.newStipend())));
    }

    @PostMapping("/{id}/amendments/{amendmentId}/decision")
    public AgreementQueries.AgreementDetail decideAmendment(@AuthenticationPrincipal AccountPrincipal p,
                                                            @PathVariable long id, @PathVariable long amendmentId,
                                                            @Valid @RequestBody AccountDtos.Decision body) {
        service.decideAmendment(p.toActor(), id, amendmentId, body.approve(), body.reason());
        return queries.detail(p.toActor(), id);
    }
}
