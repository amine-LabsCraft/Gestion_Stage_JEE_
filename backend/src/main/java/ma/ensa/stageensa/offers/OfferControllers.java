package ma.ensa.stageensa.offers;

import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import ma.ensa.stageensa.accounts.AccountDtos;
import ma.ensa.stageensa.shared.security.AccountPrincipal;
import ma.ensa.stageensa.shared.year.YearService;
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

public final class OfferControllers {

    private OfferControllers() {
    }

    @RestController
    @RequestMapping("/api/v1/catalog/offers")
    public static class CatalogController {
        private final OfferQueries queries;

        public CatalogController(OfferQueries queries) {
            this.queries = queries;
        }

        @GetMapping
        public OfferQueries.CatalogPage catalog(@AuthenticationPrincipal AccountPrincipal p,
                                                @RequestParam(required = false) String q,
                                                @RequestParam(required = false) String type,
                                                @RequestParam(required = false) String city,
                                                @RequestParam(required = false) Long companyId,
                                                @RequestParam(required = false) String skill,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "10") int size) {
            return queries.catalog(p.toActor(), q, type, city, companyId, skill, Math.max(page, 0),
                    Math.min(Math.max(size, 1), 50));
        }

        @GetMapping("/{id}")
        public OfferQueries.OfferDetail detail(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id) {
            return queries.detail(p.toActor(), id);
        }
    }

    @RestController
    @RequestMapping("/api/v1/company/offers")
    public static class CompanyOfferController {
        private final OfferService service;
        private final OfferQueries queries;

        public CompanyOfferController(OfferService service, OfferQueries queries) {
            this.service = service;
            this.queries = queries;
        }

        @GetMapping
        public List<OfferQueries.CompanyOfferRow> list(@AuthenticationPrincipal AccountPrincipal p,
                                                       @RequestParam(required = false) String status) {
            return queries.companyOffers(p.toActor(), status == null || status.isBlank() ? null : status);
        }

        @GetMapping("/{id}")
        public OfferQueries.OfferDetail detail(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id) {
            return queries.detail(p.toActor(), id);
        }

        @PostMapping
        @ResponseStatus(HttpStatus.CREATED)
        public AccountDtos.IdResponse create(@AuthenticationPrincipal AccountPrincipal p,
                                             @Valid @RequestBody OfferDtos.OfferInput body) {
            return new AccountDtos.IdResponse(service.create(p.toActor(), body));
        }

        @PutMapping("/{id}")
        public OfferQueries.OfferDetail update(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id,
                                               @Valid @RequestBody OfferDtos.OfferInput body) {
            service.update(p.toActor(), id, body);
            return queries.detail(p.toActor(), id);
        }

        @PutMapping("/{id}/published")
        public OfferQueries.OfferDetail updatePublished(@AuthenticationPrincipal AccountPrincipal p,
                                                        @PathVariable long id,
                                                        @Valid @RequestBody OfferDtos.PublishedUpdate body) {
            service.updatePublished(p.toActor(), id, body);
            return queries.detail(p.toActor(), id);
        }

        @PostMapping("/{id}/submit")
        public OfferQueries.OfferDetail submit(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id) {
            service.submit(p.toActor(), id);
            return queries.detail(p.toActor(), id);
        }

        @PostMapping("/{id}/close")
        public OfferQueries.OfferDetail close(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id) {
            service.close(p.toActor(), id);
            return queries.detail(p.toActor(), id);
        }

        @DeleteMapping("/{id}")
        public Map<String, String> delete(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id) {
            return Map.of("result", service.delete(p.toActor(), id));
        }
    }

    @RestController
    @RequestMapping("/api/v1/coordination/offers")
    public static class CoordinationOfferController {
        private final OfferService service;
        private final OfferQueries queries;
        private final YearService years;

        public CoordinationOfferController(OfferService service, OfferQueries queries, YearService years) {
            this.service = service;
            this.queries = queries;
            this.years = years;
        }

        @GetMapping("/pending")
        public List<OfferQueries.PendingOffer> pending(@AuthenticationPrincipal AccountPrincipal p) {
            return queries.pendingForCoordinator(p.toActor());
        }

        /** File paginée des décisions restantes, filtrée côté serveur par année, filière et tour (F2.3, D02). */
        @GetMapping("/pending-decisions")
        public OfferQueries.PendingPage pendingDecisions(@AuthenticationPrincipal AccountPrincipal p,
                                                         @RequestParam(required = false) Long yearId,
                                                         @RequestParam(required = false) Long programId,
                                                         @RequestParam(defaultValue = "0") int page,
                                                         @RequestParam(defaultValue = "20") int size) {
            return queries.pendingDecisions(p.toActor(), yearId == null ? years.current().id() : yearId, programId,
                    page, Math.min(Math.max(size, 1), 100));
        }

        @GetMapping
        public List<OfferQueries.CoordinatorOfferRow> list(@AuthenticationPrincipal AccountPrincipal p,
                                                           @RequestParam(required = false) Long yearId,
                                                           @RequestParam(required = false) String status) {
            return queries.coordinatorOffers(p.toActor(), yearId == null ? years.current().id() : yearId,
                    status == null || status.isBlank() ? null : status);
        }

        @GetMapping("/{id}")
        public OfferQueries.OfferDetail detail(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id) {
            return queries.detail(p.toActor(), id);
        }

        @PostMapping("/{id}/decision")
        public OfferQueries.OfferDetail decide(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long id,
                                               @Valid @RequestBody OfferDtos.ReviewDecision body) {
            service.review(p.toActor(), id, body.approve(), body.reason());
            return queries.detail(p.toActor(), id);
        }
    }
}
