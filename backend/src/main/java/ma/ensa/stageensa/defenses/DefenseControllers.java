package ma.ensa.stageensa.defenses;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import ma.ensa.stageensa.accounts.AccountDtos;
import ma.ensa.stageensa.shared.security.AccountPrincipal;
import ma.ensa.stageensa.shared.security.Role;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Module 6 : soutenances (F6.2 à F6.5). */
@RestController
@RequestMapping("/api/v1")
public class DefenseControllers {

    private final DefenseService service;
    private final DefenseQueries queries;

    public DefenseControllers(DefenseService service, DefenseQueries queries) {
        this.service = service;
        this.queries = queries;
    }

    public record JuryRequest(@NotNull Long agreementId, @NotNull List<Long> teacherIds, @NotNull Long presidentId) {
    }

    public record JuryUpdate(@NotNull List<Long> teacherIds, @NotNull Long presidentId) {
    }

    public record ScheduleRequest(@NotNull(message = "Salle obligatoire.") Long roomId,
                                  @NotNull(message = "Date et heure obligatoires.") OffsetDateTime startsAt) {
    }

    public record GradeRequest(@NotNull(message = "Note obligatoire.") BigDecimal grade) {
    }

    public record AmendmentRequest(@NotNull BigDecimal newGrade, @Size(max = 1000) String reason) {
    }

    public record UnavailabilityRequest(@NotNull OffsetDateTime startsAt, @NotNull OffsetDateTime endsAt,
                                        @Size(max = 200) String reason) {
    }

    @GetMapping("/defenses")
    public List<DefenseQueries.DefenseRow> list(@AuthenticationPrincipal AccountPrincipal p,
                                                @RequestParam(required = false) Long yearId,
                                                @RequestParam(required = false) Long programId) {
        return queries.list(p.toActor(), yearId, programId);
    }

    @PostMapping("/defenses")
    @ResponseStatus(HttpStatus.CREATED)
    public DefenseQueries.DefenseDetail constitute(@AuthenticationPrincipal AccountPrincipal p,
                                                   @Valid @RequestBody JuryRequest body) {
        long id = service.constituteJury(p.toActor(), body.agreementId(), body.teacherIds(), body.presidentId());
        return queries.detail(p.toActor(), id);
    }

    @GetMapping("/defenses/{id}")
    public DefenseQueries.DefenseDetail detail(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id) {
        return queries.detail(p.toActor(), id);
    }

    @PutMapping("/defenses/{id}/jury")
    public DefenseQueries.DefenseDetail jury(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id,
                                             @Valid @RequestBody JuryUpdate body) {
        var d = service.readable(p.toActor(), id);
        service.constituteJury(p.toActor(), d.agreementId(), body.teacherIds(), body.presidentId());
        return queries.detail(p.toActor(), id);
    }

    @PutMapping("/defenses/{id}/schedule")
    public DefenseQueries.DefenseDetail schedule(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id,
                                                 @Valid @RequestBody ScheduleRequest body) {
        service.schedule(p.toActor(), id, body.roomId(), body.startsAt().toInstant());
        return queries.detail(p.toActor(), id);
    }

    @PutMapping("/defenses/{id}/my-grade")
    public DefenseQueries.DefenseDetail grade(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id,
                                              @Valid @RequestBody GradeRequest body) {
        service.enterGrade(p.toActor(), id, body.grade());
        return queries.detail(p.toActor(), id);
    }

    @GetMapping("/defenses/{id}/minutes")
    public DefenseService.MinutesView minutes(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id) {
        return queries.detail(p.toActor(), id).minutes();
    }

    @PostMapping("/defenses/{id}/minutes/validate")
    public DefenseQueries.DefenseDetail validate(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id) {
        service.validateMinutes(p.toActor(), id);
        return queries.detail(p.toActor(), id);
    }

    @PostMapping("/defenses/{id}/grade-amendments")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountDtos.IdResponse amend(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id,
                                        @Valid @RequestBody AmendmentRequest body) {
        return new AccountDtos.IdResponse(service.requestGradeAmendment(p.toActor(), id, body.newGrade(), body.reason()));
    }

    @PostMapping("/defenses/{id}/grade-amendments/{amendmentId}/decision")
    public DefenseQueries.DefenseDetail decide(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id,
                                               @PathVariable long amendmentId,
                                               @Valid @RequestBody AccountDtos.Decision body) {
        service.decideGradeAmendment(p.toActor(), id, amendmentId, body.approve(), body.reason());
        return queries.detail(p.toActor(), id);
    }

    @GetMapping("/rooms")
    public List<DefenseQueries.Room> rooms() {
        return queries.rooms();
    }

    @GetMapping("/coordination/occupancy")
    public List<DefenseQueries.Booking> occupancy(@AuthenticationPrincipal AccountPrincipal p,
                                                  @RequestParam OffsetDateTime from, @RequestParam OffsetDateTime to) {
        p.toActor().require(Role.COORDINATEUR);
        return queries.occupancy(from.toInstant(), to.toInstant());
    }

    @GetMapping("/me/unavailabilities")
    public List<DefenseQueries.Booking> unavailabilities(@AuthenticationPrincipal AccountPrincipal p) {
        p.toActor().require(Role.ENSEIGNANT);
        return queries.myUnavailabilities(p.toActor());
    }

    @PostMapping("/me/unavailabilities")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountDtos.IdResponse declare(@AuthenticationPrincipal AccountPrincipal p,
                                          @Valid @RequestBody UnavailabilityRequest body) {
        return new AccountDtos.IdResponse(service.declareUnavailability(p.toActor(), body.startsAt().toInstant(),
                body.endsAt().toInstant(), body.reason()));
    }

    @DeleteMapping("/me/unavailabilities/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id) {
        service.removeUnavailability(p.toActor(), id);
    }
}
