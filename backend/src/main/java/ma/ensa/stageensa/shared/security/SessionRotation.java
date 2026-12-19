package ma.ensa.stageensa.shared.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;

@Component
public class SessionRotation {
    private final SecurityContextRepository repository;

    public SessionRotation(SecurityContextRepository repository) {
        this.repository = repository;
    }

    public void renew(long id, int version, HttpServletRequest request, HttpServletResponse response) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof AccountPrincipal old)
                || old.id() != id || request.getSession(false) == null) {
            return;
        }
        request.changeSessionId();
        var updated = new AccountPrincipal(id, old.email(), old.role(), old.fullName(), true, null, version);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(updated, null,
                updated.getAuthorities()));
        SecurityContextHolder.setContext(context);
        repository.saveContext(context, request, response);
    }
}
