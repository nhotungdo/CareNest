package com.carenest.backend.security;

import com.carenest.backend.entity.User;
import com.carenest.backend.enums.UserRole;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public class CustomUserDetails implements UserDetails, CredentialsContainer {
    private final Long id;
    private final String phone;
    private final UserRole role;
    private final boolean enabled;
    private transient String password;

    public CustomUserDetails(User user) {
        id = user.getId();
        phone = user.getPhone();
        role = user.getRole();
        enabled = Boolean.TRUE.equals(user.getIsActive());
        password = user.getPasswordHash();
    }

    public Long id() {
        return id;
    }

    public UserRole role() {
        return role;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name().toUpperCase(Locale.ROOT)));
    }

    @Override
    public String getUsername() {
        return phone;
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
    public void eraseCredentials() {
        password = null;
    }
}
