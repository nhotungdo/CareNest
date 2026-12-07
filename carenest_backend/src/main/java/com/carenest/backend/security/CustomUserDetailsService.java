package com.carenest.backend.security;

import com.carenest.backend.repository.UserRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {
    private final UserRepository users;

    @Override
    public CustomUserDetails loadUserByUsername(String phone) {
        return users.findByPhone(phone).map(CustomUserDetails::new)
                .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
    }

    public Optional<CustomUserDetails> findActiveUser(Long id) {
        return users.findById(id)
                .filter(user -> Boolean.TRUE.equals(user.getIsActive()))
                .map(CustomUserDetails::new);
    }
}
