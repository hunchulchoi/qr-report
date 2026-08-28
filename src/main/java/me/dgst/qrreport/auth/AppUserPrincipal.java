package me.dgst.qrreport.auth;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public final class AppUserPrincipal implements UserDetails {

    private final UUID userId;
    private final UUID organizationId;
    private final String email;
    private final UserRole role;
    private final String passwordHash;
    private final boolean enabled;

    public AppUserPrincipal(UUID userId, UUID organizationId, String email, UserRole role) {
        this(userId, organizationId, email, role, null, true);
    }

    static AppUserPrincipal authenticated(
            UUID userId,
            UUID organizationId,
            String email,
            UserRole role,
            String passwordHash,
            boolean enabled) {
        return new AppUserPrincipal(userId, organizationId, email, role, passwordHash, enabled);
    }

    private AppUserPrincipal(
            UUID userId,
            UUID organizationId,
            String email,
            UserRole role,
            String passwordHash,
            boolean enabled) {
        this.userId = userId;
        this.organizationId = organizationId;
        this.email = email;
        this.role = role;
        this.passwordHash = passwordHash;
        this.enabled = enabled;
    }

    public UUID userId() {
        return userId;
    }

    public UUID organizationId() {
        return organizationId;
    }

    public String email() {
        return email;
    }

    public UserRole role() {
        return role;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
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
        return enabled;
    }
}
