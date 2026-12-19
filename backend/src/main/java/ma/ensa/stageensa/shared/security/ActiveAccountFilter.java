package ma.ensa.stageensa.shared.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.List;
import ma.ensa.stageensa.shared.error.GlobalExceptionHandler;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Révocation effective (RG5, F1.7) : à chaque requête authentifiée, le compte doit encore exister,
 * être actif et garder le même rôle. Sinon la session est invalidée et la requête refusée en 401.
 */
public class ActiveAccountFilter extends OncePerRequestFilter {

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public ActiveAccountFilter(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AccountPrincipal principal) {
            List<String> state = jdbc.query(
                    "SELECT CONCAT(active, ':', role, ':', credentials_version) FROM account WHERE id = ?",
                    (rs, i) -> rs.getString(1), principal.id());
            String expected = "1:" + principal.role().name() + ":" + principal.version();
            if (state.isEmpty() || !expected.equals(state.get(0))) {
                SecurityContextHolder.clearContext();
                HttpSession session = request.getSession(false);
                if (session != null) {
                    session.invalidate();
                }
                response.setStatus(HttpStatus.UNAUTHORIZED.value());
                response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
                response.setCharacterEncoding("UTF-8");
                mapper.writeValue(response.getOutputStream(), GlobalExceptionHandler.problem(HttpStatus.UNAUTHORIZED,
                        "ACCOUNT_DISABLED", "La session n’est plus valide. Reconnectez-vous."));
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
