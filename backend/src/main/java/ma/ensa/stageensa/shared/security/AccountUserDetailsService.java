package ma.ensa.stageensa.shared.security;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class AccountUserDetailsService implements UserDetailsService {

    private final JdbcTemplate jdbc;

    public AccountUserDetailsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        List<AccountPrincipal> found = jdbc.query(
                "SELECT id, email, role, full_name, active, password_hash, credentials_version "
                        + "FROM account WHERE email_normalized = ?",
                (rs, i) -> new AccountPrincipal(rs.getLong("id"), rs.getString("email"),
                        Role.valueOf(rs.getString("role")), rs.getString("full_name"), rs.getBoolean("active"),
                        rs.getString("password_hash"), rs.getInt("credentials_version")),
                EmailNormalizer.normalize(username));
        if (found.isEmpty()) {
            throw new UsernameNotFoundException("unknown");
        }
        return found.get(0);
    }
}
