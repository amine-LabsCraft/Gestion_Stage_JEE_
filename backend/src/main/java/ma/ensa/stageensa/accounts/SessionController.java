package ma.ensa.stageensa.accounts;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.util.Map;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.security.AccountPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Authentification par session (F1.4) : jeton CSRF, connexion, déconnexion et profil courant. */
@RestController
@RequestMapping("/api/v1/session")
public class SessionController {

    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository contextRepository;
    private final CsrfTokenRepository csrfRepository;
    private final AccountQueries queries;

    public SessionController(AuthenticationManager authenticationManager, SecurityContextRepository contextRepository,
                             CsrfTokenRepository csrfRepository, AccountQueries queries) {
        this.authenticationManager = authenticationManager;
        this.contextRepository = contextRepository;
        this.csrfRepository = csrfRepository;
        this.queries = queries;
    }

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("headerName", token.getHeaderName(), "token", token.getToken());
    }

    @PostMapping("/login")
    public AccountQueries.Me login(@Valid @RequestBody AccountDtos.LoginRequest body, HttpServletRequest request,
                                   HttpServletResponse response) {
        Authentication auth;
        try {
            auth = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(body.email(), body.password()));
        } catch (DisabledException e) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "ACCOUNT_DISABLED",
                    "Ce compte est désactivé. Contactez la coordination.");
        } catch (BadCredentialsException e) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", "Adresse ou mot de passe incorrect.");
        } catch (AuthenticationException e) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", "Adresse ou mot de passe incorrect.");
        }
        // Protection contre la fixation de session puis rotation du jeton CSRF.
        HttpSession existing = request.getSession(false);
        if (existing != null) {
            request.changeSessionId();
        } else {
            request.getSession(true);
        }
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        contextRepository.saveContext(context, request, response);
        rotateCsrf(request, response);
        AccountPrincipal principal = (AccountPrincipal) auth.getPrincipal();
        return queries.me(principal.toActor());
    }

    @PostMapping("/logout")
    public Map<String, Boolean> logout(HttpServletRequest request, HttpServletResponse response) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        rotateCsrf(request, response);
        return Map.of("loggedOut", true);
    }

    @GetMapping("/me")
    public AccountQueries.Me me(@AuthenticationPrincipal AccountPrincipal principal) {
        return queries.me(principal == null ? null : principal.toActor());
    }

    private void rotateCsrf(HttpServletRequest request, HttpServletResponse response) {
        csrfRepository.saveToken(null, request, response);
        CsrfToken fresh = csrfRepository.generateToken(request);
        csrfRepository.saveToken(fresh, request, response);
        request.setAttribute(CsrfToken.class.getName(), fresh);
    }
}
