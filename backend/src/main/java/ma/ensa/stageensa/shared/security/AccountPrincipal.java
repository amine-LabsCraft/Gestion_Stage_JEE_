package ma.ensa.stageensa.shared.security;

import java.io.Serial;
import java.util.Collection;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/** Principal stocké en session. Le mot de passe haché n'est conservé que pendant l'authentification. */
public class AccountPrincipal implements UserDetails, org.springframework.security.core.CredentialsContainer {

    @Serial
    private static final long serialVersionUID = 1L;

    private final long id;
    private final String email;
    private final Role role;
    private final String fullName;
    private final boolean active;
    private String passwordHash;
    private final int version;

    public AccountPrincipal(long id, String email, Role role, String fullName, boolean active, String passwordHash) {
        this(id, email, role, fullName, active, passwordHash, 0);
    }

    public AccountPrincipal(long id, String email, Role role, String fullName, boolean active, String passwordHash,
                            int version) {
        this.version = version;
        this.id = id;
        this.email = email;
        this.role = role;
        this.fullName = fullName;
        this.active = active;
        this.passwordHash = passwordHash;
    }

    public Actor toActor() {
        return new Actor(id, role, fullName, email);
    }

    public long id() {
        return id;
    }

    public Role role() {
        return role;
    }

    public String fullName() {
        return fullName;
    }

    public String email() {
        return email;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority(role.authority()));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isEnabled() {
        return active;
    }

    public int version() {
        return version;
    }

    @Override
    public void eraseCredentials() {
        this.passwordHash = null;
    }
}
