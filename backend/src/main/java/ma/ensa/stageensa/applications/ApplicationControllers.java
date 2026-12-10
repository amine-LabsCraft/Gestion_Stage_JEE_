package ma.ensa.stageensa.applications;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import ma.ensa.stageensa.accounts.AccountDtos;
import ma.ensa.stageensa.shared.security.AccountPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class ApplicationControllers {

    private final ApplicationService service;
    private final ApplicationQueries queries;

    public ApplicationControllers(ApplicationService service, ApplicationQueries queries) {
        this.service = service;
        this.queries = queries;
    }

    public record InterviewRequest(@NotNull(message = "Date obligatoire.") OffsetDateTime scheduledAt,
                                   @Size(max = 200) String location, @Size(max = 300) String videoLink) {
    }

    public record RejectRequest(@Size(max = 1000) String reason) {
    }

    @PostMapping(value = "/offers/{offerId}/applications", consumes = "multipart/form-data")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountDtos.IdResponse apply(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long offerId,
                                        @RequestParam(required = false) String message,
                                        @RequestParam(defaultValue = "false") boolean useProfileCv,
                                        @RequestPart(value = "cv", required = false) MultipartFile cv,
                                        @RequestPart(value = "letter", required = false) MultipartFile letter) {
        if (message != null && message.length() > 2000) {
            throw ma.ensa.stageensa.shared.error.BusinessException.invalidField("message", "2000 caractères au plus.");
        }
        return new AccountDtos.IdResponse(service.apply(p.toActor(), offerId, message, cv, useProfileCv, letter));
    }

    @GetMapping("/me/applications")
    public List<ApplicationQueries.ApplicationRow> mine(@AuthenticationPrincipal AccountPrincipal p) {
        return queries.mine(p.toActor());
    }

    @GetMapping("/company/applications")
    public List<ApplicationQueries.ApplicationRow> company(@AuthenticationPrincipal AccountPrincipal p,
                                                           @RequestParam(required = false) Long offerId,
                                                           @RequestParam(required = false) String status) {
        return queries.forCompany(p.toActor(), offerId, status);
    }

    @GetMapping("/applications/{id}")
    public ApplicationQueries.ApplicationRow detail(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id) {
        return queries.detail(p.toActor(), id);
    }

    @PostMapping("/applications/{id}/review")
    public ApplicationQueries.ApplicationRow review(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id) {
        service.review(p.toActor(), id);
        return queries.detail(p.toActor(), id);
    }

    @PostMapping("/applications/{id}/interview")
    public ApplicationQueries.ApplicationRow interview(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id,
                                                       @Valid @RequestBody InterviewRequest body) {
        service.scheduleInterview(p.toActor(), id, body.scheduledAt().toInstant(), body.location(), body.videoLink());
        return queries.detail(p.toActor(), id);
    }

    @PostMapping("/applications/{id}/accept")
    public ApplicationQueries.ApplicationRow accept(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id) {
        service.accept(p.toActor(), id);
        return queries.detail(p.toActor(), id);
    }

    @PostMapping("/applications/{id}/reject")
    public ApplicationQueries.ApplicationRow reject(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id,
                                                    @Valid @RequestBody RejectRequest body) {
        service.reject(p.toActor(), id, body.reason());
        return queries.detail(p.toActor(), id);
    }

    @PostMapping("/applications/{id}/withdraw")
    public ApplicationQueries.ApplicationRow withdraw(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id) {
        service.withdraw(p.toActor(), id);
        return queries.detail(p.toActor(), id);
    }

    @PostMapping("/applications/{id}/confirm")
    public ApplicationService.Confirmation confirm(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id) {
        return service.confirm(p.toActor(), id);
    }
}
