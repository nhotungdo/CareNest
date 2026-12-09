package com.carenest.backend.security;

import com.carenest.backend.enums.UserRole;
import java.util.Collection;
import java.util.List;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public class CustomUserDetails implements UserDetails, CredentialsContainer {
    private final String id;
    private final String identifier;
    private final UserRole role;
    private final boolean enabled;
    private final boolean locked;
    private final String fullName;
    private transient String password;

    public CustomUserDetails(String id, String identifier, UserRole role, boolean enabled,
                             boolean locked, String password) {
        this(id, identifier, role, enabled, locked, password, null);
    }

    public CustomUserDetails(String id, String identifier, UserRole role, boolean enabled,
                             boolean locked, String password, String fullName) {
        this.id = id;
        this.identifier = identifier;
        this.role = role;
        this.enabled = enabled;
        this.locked = locked;
        this.password = password;
        this.fullName = fullName;
    }

    public String id() {
        return id;
    }

    public UserRole role() {
        return role;
    }

    public String fullName() {
        return fullName;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getUsername() {
        return identifier;
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public boolean isAccountNonLocked() {
        return !locked;
    }

    @Override
    public void eraseCredentials() {
        password = null;
    }
}
