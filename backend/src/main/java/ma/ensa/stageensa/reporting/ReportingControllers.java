package ma.ensa.stageensa.reporting;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Map;
import ma.ensa.stageensa.accounts.AccountDtos;
import ma.ensa.stageensa.accounts.AccountQueries;
import ma.ensa.stageensa.accounts.Scopes;
import ma.ensa.stageensa.shared.audit.AuditService;
import ma.ensa.stageensa.shared.notify.NotificationService;
import ma.ensa.stageensa.shared.params.ParameterService;
import ma.ensa.stageensa.shared.security.AccountPrincipal;
import ma.ensa.stageensa.shared.security.Role;
import ma.ensa.stageensa.shared.year.YearService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Module 7 : notifications, tableaux de bord, exports, journal, paramètres et années (F7.1 à F7.5, RG46 à RG48). */
@RestController
@RequestMapping("/api/v1")
public class ReportingControllers {

    private final ReportingQueries reporting;
    private final NotificationService notifications;
    private final AuditService audit;
    private final ParameterService parameters;
    private final YearService years;
    private final YearAdminService yearAdmin;
    private final AccountQueries accounts;
    private final Scopes scopes;

    public ReportingControllers(ReportingQueries reporting, NotificationService notifications, AuditService audit,
                                ParameterService parameters, YearService years, YearAdminService yearAdmin,
                                AccountQueries accounts, Scopes scopes) {
        this.reporting = reporting;
        this.notifications = notifications;
        this.audit = audit;
        this.parameters = parameters;
        this.years = years;
        this.yearAdmin = yearAdmin;
        this.accounts = accounts;
        this.scopes = scopes;
    }

    // ------------------------------------------------------- notifications

    public record NotificationList(long unread, List<NotificationService.NotificationView> items) {
    }

    @GetMapping("/notifications")
    public NotificationList notifications(@AuthenticationPrincipal AccountPrincipal p,
                                          @RequestParam(defaultValue = "false") boolean unreadOnly,
                                          @RequestParam(defaultValue = "50") int limit) {
        long id = p.toActor().id();
        return new NotificationList(notifications.unreadCount(id),
                notifications.list(id, unreadOnly, Math.max(1, Math.min(limit, 200))));
    }

    @PostMapping("/notifications/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id) {
        notifications.markRead(p.toActor().id(), id);
    }

    @PostMapping("/notifications/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void readAll(@AuthenticationPrincipal AccountPrincipal p) {
        notifications.markAllRead(p.toActor().id());
    }

    // ---------------------------------------------------------- dashboards

    @GetMapping("/me/dashboard")
    public ReportingQueries.StudentDashboard studentDashboard(@AuthenticationPrincipal AccountPrincipal p) {
        return reporting.student(p.toActor());
    }

    @GetMapping("/coordination/dashboard")
    public ReportingQueries.CoordinatorDashboard dashboard(@AuthenticationPrincipal AccountPrincipal p,
                                                           @RequestParam(required = false) Long yearId,
                                                           @RequestParam(required = false) Long programId) {
        return reporting.coordinator(p.toActor(), yearId, programId);
    }

    @GetMapping("/coordination/exports/{list}")
    public ResponseEntity<byte[]> export(@AuthenticationPrincipal AccountPrincipal p, @PathVariable String list,
                                         @RequestParam(required = false) Long yearId,
                                         @RequestParam(required = false) Long programId) {
        var export = reporting.export(p.toActor(), list, yearId, programId);
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(export.filename()).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(export.content());
    }

    @GetMapping("/coordination/teachers/load")
    public List<AccountQueries.TeacherLoad> loads(@AuthenticationPrincipal AccountPrincipal p,
                                                  @RequestParam(required = false) Long yearId) {
        p.toActor().require(Role.COORDINATEUR);
        long y = yearId == null ? years.current().id() : years.get(yearId).id();
        return accounts.teacherLoads(y, parameters.rules(y).get(ma.ensa.stageensa.shared.params.RuleKey.MAX_SUPERVISED));
    }

    // ---------------------------------------------------- journal (F7.5)

    @GetMapping("/coordination/audit")
    public AuditService.AuditPage audit(@AuthenticationPrincipal AccountPrincipal p,
                                        @RequestParam(required = false) Long yearId,
                                        @RequestParam(required = false) String action,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "50") int size) {
        p.toActor().require(Role.COORDINATEUR);
        long y = yearId == null ? years.current().id() : years.get(yearId).id();
        return audit.search(y, scopes.coordinatorPrograms(p.toActor().id()), action, Math.max(0, page),
                Math.max(1, Math.min(size, 200)));
    }

    // ------------------------------------------------- paramètres (RG46)

    @GetMapping("/coordination/years")
    public List<AccountQueries.YearView> yearsList(@AuthenticationPrincipal AccountPrincipal p) {
        p.toActor().require(Role.COORDINATEUR);
        return accounts.yearViews();
    }

    @GetMapping("/coordination/years/{id}/parameters")
    public List<ParameterService.ParameterView> parameters(@AuthenticationPrincipal AccountPrincipal p,
                                                           @PathVariable long id) {
        p.toActor().require(Role.COORDINATEUR);
        years.get(id);
        return parameters.list(id);
    }

    public record ParameterUpdate(@NotNull Map<String, Integer> values) {
    }

    @PutMapping("/coordination/years/{id}/parameters")
    public List<ParameterService.ParameterView> updateParameters(@AuthenticationPrincipal AccountPrincipal p,
                                                                 @PathVariable long id,
                                                                 @RequestBody ParameterUpdate body) {
        p.toActor().require(Role.COORDINATEUR);
        return parameters.update(p.toActor(), id, body.values() == null ? Map.of() : body.values());
    }

    // --------------------------------------------------------- années (RG48)

    @PostMapping("/coordination/years")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountDtos.IdResponse openNext(@AuthenticationPrincipal AccountPrincipal p) {
        return new AccountDtos.IdResponse(yearAdmin.openNextYear(p.toActor()));
    }

    @PostMapping("/coordination/years/{id}/archive")
    public List<AccountQueries.YearView> archive(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id) {
        yearAdmin.archive(p.toActor(), id);
        return accounts.yearViews();
    }
}
