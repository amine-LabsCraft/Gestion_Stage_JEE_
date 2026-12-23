package ma.ensa.stageensa.accounts;

import jakarta.validation.Valid;
import java.util.List;
import ma.ensa.stageensa.shared.params.ParameterService;
import ma.ensa.stageensa.shared.params.RuleKey;
import ma.ensa.stageensa.shared.security.AccountPrincipal;
import ma.ensa.stageensa.shared.year.YearService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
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

/** Contrôleurs REST du module comptes : conversion des DTO et délégation aux services. */
public final class AccountControllers {

    private AccountControllers() {
    }

    @RestController
    @RequestMapping("/api/v1/registration")
    public static class RegistrationController {
        private final AccountService service;
        private final AccountQueries queries;

        public RegistrationController(AccountService service, AccountQueries queries) {
            this.service = service;
            this.queries = queries;
        }

        @GetMapping("/programs")
        public List<AccountQueries.ProgramView> programs() {
            return queries.programs();
        }

        @PostMapping("/students")
        @ResponseStatus(HttpStatus.CREATED)
        public AccountDtos.IdResponse student(@Valid @RequestBody AccountDtos.StudentRegistration body) {
            return new AccountDtos.IdResponse(service.registerStudent(body));
        }

        @PostMapping("/companies")
        @ResponseStatus(HttpStatus.CREATED)
        public AccountDtos.IdResponse company(@Valid @RequestBody AccountDtos.CompanyRegistration body) {
            return new AccountDtos.IdResponse(service.registerCompany(body));
        }
    }

    @RestController
    @RequestMapping("/api/v1/me")
    public static class ProfileController {
        private final AccountService service;
        private final ProfileService profiles;

        public ProfileController(AccountService service, ProfileService profiles) {
            this.service = service;
            this.profiles = profiles;
        }

        @GetMapping("/profile")
        public ProfileService.Profile profile(@AuthenticationPrincipal AccountPrincipal p) {
            return profiles.get(p.toActor());
        }

        @PutMapping("/profile")
        public ProfileService.Profile update(@AuthenticationPrincipal AccountPrincipal p,
                                             @Valid @RequestBody AccountDtos.ProfileUpdate body) {
            profiles.update(p.toActor(), body);
            return profiles.get(p.toActor());
        }

        /** Photo du compte connecté : aucune route ne donne celle d'une autre personne. */
        @GetMapping(value = "/photo", produces = MediaType.IMAGE_JPEG_VALUE)
        public ResponseEntity<byte[]> photo(@AuthenticationPrincipal AccountPrincipal p) {
            return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG)
                    .header("X-Content-Type-Options", "nosniff")
                    .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                    .body(profiles.photo(p.toActor()));
        }

        @PostMapping("/photo")
        public ProfileService.Profile storePhoto(@AuthenticationPrincipal AccountPrincipal p,
                                                 @RequestPart("file") MultipartFile file) {
            profiles.storePhoto(p.toActor(), file);
            return profiles.get(p.toActor());
        }

        @DeleteMapping("/photo")
        @ResponseStatus(HttpStatus.NO_CONTENT)
        public void deletePhoto(@AuthenticationPrincipal AccountPrincipal p) {
            profiles.deletePhoto(p.toActor());
        }

        @PostMapping("/cv")
        public AccountDtos.IdResponse cv(@AuthenticationPrincipal AccountPrincipal p,
                                         @RequestPart("file") MultipartFile file) {
            return new AccountDtos.IdResponse(service.uploadCv(p.toActor(), file));
        }
    }

    @RestController
    @RequestMapping("/api/v1/coordination")
    public static class CoordinationAccountsController {
        private final AccountService service;
        private final AccountQueries queries;
        private final YearService years;
        private final ParameterService parameters;

        public CoordinationAccountsController(AccountService service, AccountQueries queries, YearService years,
                                              ParameterService parameters) {
            this.service = service;
            this.queries = queries;
            this.years = years;
            this.parameters = parameters;
        }

        @GetMapping("/accounts")
        public AccountQueries.AccountPage accounts(@AuthenticationPrincipal AccountPrincipal p,
                                                   @RequestParam(required = false) String role,
                                                   @RequestParam(required = false) String q,
                                                   @RequestParam(required = false) Boolean active,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
            return queries.list(p.toActor(), role, q, active, Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        }

        @PostMapping("/accounts/{id}/activation")
        public void activation(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id,
                               @Valid @RequestBody AccountDtos.Activation body) {
            service.setActive(p.toActor(), id, body.active(), body.reason());
        }

        @DeleteMapping("/accounts/{id}")
        @ResponseStatus(HttpStatus.NO_CONTENT)
        public void delete(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id) {
            service.delete(p.toActor(), id);
        }

        @PostMapping("/teachers")
        @ResponseStatus(HttpStatus.CREATED)
        public AccountDtos.IdResponse teacher(@AuthenticationPrincipal AccountPrincipal p,
                                              @Valid @RequestBody AccountDtos.TeacherCreation body) {
            return new AccountDtos.IdResponse(service.createTeacher(p.toActor(), body));
        }

        @GetMapping("/teachers")
        public List<AccountQueries.TeacherLoad> teachers(@RequestParam(required = false) Long yearId) {
            long year = yearId == null ? years.current().id() : yearId;
            return queries.teacherLoads(year, parameters.rules(year).get(RuleKey.MAX_SUPERVISED));
        }

        @GetMapping("/companies")
        public List<AccountQueries.CompanyRow> companies(@RequestParam(required = false) String status) {
            return queries.companies(status == null || status.isBlank() ? null : status);
        }

        @PostMapping("/companies/{id}/decision")
        public void decide(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id,
                           @Valid @RequestBody AccountDtos.Decision body) {
            service.decideCompany(p.toActor(), id, body.approve(), body.reason());
        }
    }

    @RestController
    @RequestMapping("/api/v1/company")
    public static class CompanyMembersController {
        private final AccountService service;
        private final AccountQueries queries;
        private final Scopes scopes;

        public CompanyMembersController(AccountService service, AccountQueries queries, Scopes scopes) {
            this.service = service;
            this.queries = queries;
            this.scopes = scopes;
        }

        @GetMapping("/members")
        public List<AccountQueries.MemberRow> members(@AuthenticationPrincipal AccountPrincipal p) {
            return queries.members(scopes.requireMembership(p.toActor()).companyId());
        }

        @PostMapping("/members")
        @ResponseStatus(HttpStatus.CREATED)
        public AccountDtos.IdResponse addTutor(@AuthenticationPrincipal AccountPrincipal p,
                                               @Valid @RequestBody AccountDtos.TutorCreation body) {
            return new AccountDtos.IdResponse(service.addTutor(p.toActor(), body));
        }
    }
}
