package me.dgst.qrreport.auth;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class AppUserDetailsService implements UserDetailsService {

    private final JdbcTemplate jdbcTemplate;

    public AppUserDetailsService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        return jdbcTemplate.query("""
                        SELECT u.id, u.organization_id, u.email, u.password_hash, u.role,
                               CASE WHEN u.status = 'ACTIVE'
                                      AND (u.role = 'ADMIN' OR o.status = 'ACTIVE')
                                    THEN TRUE ELSE FALSE END AS enabled
                        FROM users u
                        LEFT JOIN organizations o ON o.id = u.organization_id
                        WHERE lower(u.email) = lower(?)
                        """,
                (resultSet, rowNumber) -> AppUserPrincipal.authenticated(
                        resultSet.getObject("id", UUID.class),
                        resultSet.getObject("organization_id", UUID.class),
                        resultSet.getString("email"),
                        UserRole.valueOf(resultSet.getString("role")),
                        resultSet.getString("password_hash"),
                        resultSet.getBoolean("enabled")),
                email).stream().findFirst()
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
    }
}
