package com.carenest.backend.security;

import com.carenest.backend.repository.AuthTokenRevocationRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.web.filter.OncePerRequestFilter;

public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtTokenProvider tokens;
    private final CustomUserDetailsService users;
    private final ApiAuthenticationEntryPoint entryPoint;
    private final AuthTokenRevocationRepository revocations;
    private final DefaultBearerTokenResolver resolver = new DefaultBearerTokenResolver();

    public JwtAuthenticationFilter(
            JwtTokenProvider tokens,
            CustomUserDetailsService users,
            ApiAuthenticationEntryPoint entryPoint) {
        this(tokens, users, entryPoint, null);
    }

    public JwtAuthenticationFilter(
            JwtTokenProvider tokens,
            CustomUserDetailsService users,
            ApiAuthenticationEntryPoint entryPoint,
            AuthTokenRevocationRepository revocations) {
        this.tokens = tokens;
        this.users = users;
        this.entryPoint = entryPoint;
        this.revocations = revocations;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        try {
            String token = resolver.resolve(request);
            if (token != null) {
                var identity = tokens.decodeIdentity(token);
                if (revocations != null) {
                    var revoked = revocations.findByAccountIdAndAccountRole(identity.id(), identity.role());
                    if (revoked.isPresent()) {
                        Instant revokedBefore = revoked.get().getRevokedBefore().toInstant(ZoneOffset.UTC);
                        if (identity.issuedAt() == null || !identity.issuedAt().isAfter(revokedBefore)) {
                            throw new JwtException("Token has been revoked");
                        }
                    }
                }
                CustomUserDetails user = users.findActiveUser(identity.id(), identity.role())
                        .orElseThrow(() -> new JwtException("Inactive or missing user"));
                user.eraseCredentials();
                var authentication = UsernamePasswordAuthenticationToken.authenticated(
                        user, null, user.getAuthorities());
                var context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(authentication);
                SecurityContextHolder.setContext(context);
            }
        } catch (JwtException | OAuth2AuthenticationException ex) {
            SecurityContextHolder.clearContext();
            entryPoint.commence(request, response, new BadCredentialsException("Invalid bearer token", ex));
            return;
        }
        chain.doFilter(request, response);
    }
}
