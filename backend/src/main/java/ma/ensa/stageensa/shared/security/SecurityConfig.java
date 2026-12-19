package ma.ensa.stageensa.shared.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.function.Supplier;
import ma.ensa.stageensa.shared.error.GlobalExceptionHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.util.StringUtils;

/**
 * Session serveur (cookie HttpOnly, SameSite=Lax) et protection CSRF par jeton double-soumission
 * lisible par la SPA. Les autorisations contextualisées sont recalculées dans les services (RG6).
 */
@Configuration
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public CsrfTokenRepository csrfTokenRepository() {
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repository.setCookieCustomizer(c -> c.sameSite("Lax").path("/"));
        return repository;
    }

    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    public AuthenticationManager authenticationManager(AccountUserDetailsService users, PasswordEncoder encoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(encoder);
        ProviderManager manager = new ProviderManager(provider);
        manager.setEraseCredentialsAfterAuthentication(true);
        return manager;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, CsrfTokenRepository csrfRepository,
                                           SecurityContextRepository contextRepository, JdbcTemplate jdbc,
                                           ObjectMapper mapper) throws Exception {
        http
                .csrf(csrf -> csrf.csrfTokenRepository(csrfRepository)
                        .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler()))
                .securityContext(sc -> sc.securityContextRepository(contextRepository))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .formLogin(f -> f.disable())
                .httpBasic(b -> b.disable())
                .logout(l -> l.disable())
                .headers(h -> h.frameOptions(f -> f.deny())
                        .contentSecurityPolicy(c -> c.policyDirectives(
                                "default-src 'self'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; "
                                        + "script-src 'self'; frame-ancestors 'none'")))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/api/v1/session/csrf", "/api/v1/session/me",
                                "/api/v1/registration/programs").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/session/login", "/api/v1/session/logout",
                                "/api/v1/session/password/forgot", "/api/v1/session/password/check",
                                "/api/v1/session/password/set",
                                "/api/v1/registration/students", "/api/v1/registration/companies").permitAll()
                        .requestMatchers("/api/v1/openapi/**", "/api/v1/docs/**", "/swagger-ui/**",
                                "/actuator/health").permitAll()
                        // Ressources statiques de Swagger UI : /api/v1/docs redirige vers /api/v1/swagger-ui/index.html.
                        // Lecture seule ; le contrat lui-même (/api/v1/openapi) est déjà public.
                        .requestMatchers(HttpMethod.GET, "/api/v1/swagger-ui/**").permitAll()
                        .requestMatchers("/api/v1/coordination/**").hasRole(Role.COORDINATEUR.name())
                        .requestMatchers("/api/v1/company/**").hasRole(Role.ENTREPRISE.name())
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().permitAll())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) -> writeProblem(res, mapper, HttpStatus.UNAUTHORIZED,
                                "UNAUTHENTICATED", "Session absente ou expirée. Reconnectez-vous."))
                        .accessDeniedHandler((req, res, ex) -> {
                            boolean csrf = ex instanceof org.springframework.security.web.csrf.CsrfException;
                            writeProblem(res, mapper, HttpStatus.FORBIDDEN, csrf ? "CSRF_INVALID" : "FORBIDDEN",
                                    csrf ? "Jeton de sécurité manquant ou expiré. Rechargez la page."
                                            : "Action non autorisée pour ce profil.");
                        }))
                .addFilterBefore(new ActiveAccountFilter(jdbc, mapper), AnonymousAuthenticationFilter.class);
        return http.build();
    }

    static void writeProblem(HttpServletResponse res, ObjectMapper mapper, HttpStatus status, String code,
                             String message) throws java.io.IOException {
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        mapper.writeValue(res.getOutputStream(), GlobalExceptionHandler.problem(status, code, message));
    }

    /** Gestionnaire recommandé par Spring Security pour une SPA (en-tête X-XSRF-TOKEN). */
    static final class SpaCsrfTokenRequestHandler implements CsrfTokenRequestHandler {
        private final CsrfTokenRequestHandler plain = new CsrfTokenRequestAttributeHandler();
        private final CsrfTokenRequestHandler xor = new XorCsrfTokenRequestAttributeHandler();

        @Override
        public void handle(HttpServletRequest request, HttpServletResponse response, Supplier<CsrfToken> csrfToken) {
            this.xor.handle(request, response, csrfToken);
            csrfToken.get();
        }

        @Override
        public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken csrfToken) {
            String headerValue = request.getHeader(csrfToken.getHeaderName());
            return (StringUtils.hasText(headerValue) ? this.plain : this.xor)
                    .resolveCsrfTokenValue(request, csrfToken);
        }
    }
}
