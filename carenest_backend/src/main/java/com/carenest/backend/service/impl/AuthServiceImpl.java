package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.LoginRequest;
import com.carenest.backend.dto.request.RegisterRequest;
import com.carenest.backend.dto.response.AuthResponse;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.NotImplementedException;
import com.carenest.backend.exception.UnauthorizedException;
import com.carenest.backend.security.JwtTokenProvider;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.AuthService;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {
    private final AuthenticationManager authentication;
    private final JwtTokenProvider tokens;

    @Override
    public AuthResponse login(LoginRequest request) {
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new UnauthorizedException();
        }
        var credentials = UsernamePasswordAuthenticationToken.unauthenticated(request.accountType().name() + ":" + request.identifier(), request.password());
        var principal = (CustomUserDetails) authentication.authenticate(credentials).getPrincipal();
        return new AuthResponse(tokens.issue(principal), "Bearer", tokens.expirationMs());
    }

    @Override
    public void register(RegisterRequest request) {
        if (request.accountType() != UserRole.FAMILY_MEMBER && request.accountType() != UserRole.CAREGIVER) {
            throw new ForbiddenException();
        }
        throw new NotImplementedException();
    }
}
