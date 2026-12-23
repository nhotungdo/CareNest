package com.carenest.backend.config;

import com.carenest.backend.repository.AuthTokenRevocationRepository;
import com.carenest.backend.security.ApiAccessDeniedHandler;
import com.carenest.backend.security.ApiAuthenticationEntryPoint;
import com.carenest.backend.security.CustomUserDetailsService;
import com.carenest.backend.security.JwtAuthenticationFilter;
import com.carenest.backend.security.JwtTokenProvider;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtTokenProvider tokens,
            CustomUserDetailsService users, ApiAuthenticationEntryPoint entryPoint,
            ApiAccessDeniedHandler deniedHandler, Environment environment,
            ObjectProvider<AuthTokenRevocationRepository> tokenRevocations) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .headers(headers -> headers
                        .contentTypeOptions(Customizer.withDefaults())
                        .frameOptions(frame -> frame.deny())
                        .cacheControl(Customizer.withDefaults())
                        .referrerPolicy(referrer -> referrer.policy(
                                ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(errors -> errors.authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(deniedHandler))
                .authorizeHttpRequests(routes -> {
                    if (environment.acceptsProfiles(Profiles.of("dev & !prod"))) {
                        routes.requestMatchers("/v3/api-docs", "/v3/api-docs/**",
                                "/swagger-ui.html", "/swagger-ui/**").permitAll();
                    }
                    routes.requestMatchers(HttpMethod.POST,
                                    "/api/v1/auth/login",
                                    "/api/v1/auth/auto-login",
                                    "/api/v1/auth/watch-login",
                                    "/api/v1/auth/login/send-otp",
                                    "/api/v1/auth/login/verify-otp",
                                    "/api/v1/auth/send-otp",
                                    "/api/v1/auth/verify-otp",
                                    "/api/v1/auth/register",
                                    "/api/v1/auth/medical-record/preview",
                                    "/api/v1/auth/forgot-password/send-otp",
                                    "/api/v1/auth/forgot-password/verify-otp",
                                    "/api/v1/auth/forgot-password/reset")
                            .permitAll()
                            .requestMatchers(HttpMethod.GET, "/api/v1/auth/ping")
                            .permitAll()
                            .requestMatchers(HttpMethod.GET, "/api/v1/auth/me")
                            .hasAnyRole("ADMIN", "MANAGER", "STAFF", "FAMILY_MEMBER", "CAREGIVER", "ELDER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/auth/permissions")
                            .hasAnyRole("ADMIN", "MANAGER", "STAFF")
                            .requestMatchers(HttpMethod.POST, "/api/v1/auth/logout")
                            .hasAnyRole("ADMIN", "MANAGER", "STAFF", "FAMILY_MEMBER", "CAREGIVER", "ELDER")
                            .requestMatchers(HttpMethod.GET,
                                    "/api/v1/admins/accounts",
                                    "/api/v1/admins/roles-permissions",
                                    "/api/v1/admins/api-keys",
                                    "/api/v1/admins/api-keys/runtime-status",
                                    "/api/v1/admins/audit-logs",
                                    "/api/v1/admins/website-settings",
                                    "/api/v1/admins/system-updates",
                                    "/api/v1/admins/{id}")
                            .hasRole("ADMIN")
                            .requestMatchers(HttpMethod.POST,
                                    "/api/v1/admins/accounts",
                                    "/api/v1/admins/api-keys",
                                    "/api/v1/admins/api-keys/{id}/rotate",
                                    "/api/v1/admins/api-keys/{id}/test",
                                    "/api/v1/admins/api-keys/runtime-test",
                                    "/api/v1/admins/system-updates",
                                    "/api/v1/admins/system-updates/{id}/deploy",
                                    "/api/v1/admins/system-updates/{id}/rollback").hasRole("ADMIN")
                            .requestMatchers(HttpMethod.PUT,
                                    "/api/v1/admins/accounts/{role}/{id}",
                                    "/api/v1/admins/roles-permissions/{role}",
                                    "/api/v1/admins/website-settings").hasRole("ADMIN")
                            .requestMatchers(HttpMethod.PATCH,
                                    "/api/v1/admins/accounts/{role}/{id}/status",
                                    "/api/v1/admins/api-keys/{id}/revoke")
                            .hasRole("ADMIN")
                            .requestMatchers(HttpMethod.DELETE, "/api/v1/admins/api-keys/{id}")
                            .hasRole("ADMIN")
                            .requestMatchers(HttpMethod.GET, "/api/v1/staffs/me/elders").hasRole("STAFF")
                            .requestMatchers(HttpMethod.GET, "/api/v1/staffs/{id}/assigned-elders")
                            .hasAnyRole("STAFF", "MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.PUT, "/api/v1/staffs/{id}/assigned-elders")
                            .hasAnyRole("MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.GET, "/api/v1/staffs").hasAnyRole("MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.GET, "/api/v1/staffs/{id}").hasAnyRole("STAFF", "MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.POST, "/api/v1/staffs").hasAnyRole("MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.PUT, "/api/v1/staffs/{id}").hasAnyRole("MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.PATCH, "/api/v1/staffs/{id}/duty-status",
                                    "/api/v1/staffs/{id}/account-status").hasAnyRole("MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.GET, "/api/v1/shifts/me").hasRole("STAFF")
                            .requestMatchers("/api/v1/shifts", "/api/v1/shifts/**").hasAnyRole("MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.GET, "/api/v1/staff-attendance/me/current").hasRole("STAFF")
                            .requestMatchers(HttpMethod.POST, "/api/v1/staff-attendance/check-in",
                                    "/api/v1/staff-attendance/check-out").hasRole("STAFF")
                            .requestMatchers(HttpMethod.GET, "/api/v1/staff-attendance").hasAnyRole("MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.GET, "/api/v1/reports/**").hasAnyRole("MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.GET, "/api/v1/shift-handovers", "/api/v1/shift-handovers/briefing")
                            .hasRole("STAFF")
                            .requestMatchers(HttpMethod.POST, "/api/v1/shift-handovers").hasRole("STAFF")
                            .requestMatchers(HttpMethod.PATCH, "/api/v1/shift-handovers/{id}/acknowledge").hasRole("STAFF")
                            .requestMatchers(HttpMethod.GET, "/api/v1/verification-templates")
                            .hasAnyRole("STAFF", "MANAGER", "ADMIN")
                            .requestMatchers("/api/v1/verification-templates", "/api/v1/verification-templates/**")
                            .hasAnyRole("MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.GET, "/api/v1/managers/{id}").hasRole("MANAGER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/family-members/{id}").hasRole("FAMILY_MEMBER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/caregivers").hasAnyRole("ADMIN", "MANAGER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/caregivers/{id}")
                            .hasAnyRole("CAREGIVER", "MANAGER")
                            .requestMatchers(HttpMethod.PATCH, "/api/v1/caregivers/{id}/recruitment")
                            .hasRole("MANAGER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/caregiver-profiles/pending").hasRole("MANAGER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/caregiver-profiles/me").hasRole("CAREGIVER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/caregiver-profiles/{id}",
                                    "/api/v1/caregiver-profiles/{id}/documents/{type}")
                            .hasAnyRole("CAREGIVER", "MANAGER")
                            .requestMatchers(HttpMethod.PUT, "/api/v1/caregiver-profiles/me",
                                    "/api/v1/caregiver-profiles/me/work-area",
                                    "/api/v1/caregiver-profiles/me/documents/{type}").hasRole("CAREGIVER")
                            .requestMatchers(HttpMethod.POST, "/api/v1/caregiver-profiles/me/submit").hasRole("CAREGIVER")
                            .requestMatchers(HttpMethod.POST, "/api/v1/caregiver-profiles/{id}/review").hasRole("MANAGER")
                            .requestMatchers("/api/v1/caregiver-work-settings/me/**").hasRole("CAREGIVER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/elders", "/api/v1/elders/{id}")
                            .hasAnyRole("FAMILY_MEMBER", "ELDER", "STAFF", "MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.GET, "/api/v1/job-history")
                            .hasAnyRole("FAMILY_MEMBER", "CAREGIVER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/caregiver-reviews/{id}").hasRole("FAMILY_MEMBER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/manager/caregiver-reviews").hasRole("MANAGER")
                            .requestMatchers(HttpMethod.PUT, "/api/v1/manager/caregiver-reviews/{id}/handled").hasRole("MANAGER")
                            .requestMatchers(HttpMethod.GET,
                                    "/api/v1/vital-records",
                                    "/api/v1/smartwatches", "/api/v1/smartwatches/{id}")
                            .hasAnyRole("FAMILY_MEMBER", "ELDER", "STAFF", "MANAGER")
                            .requestMatchers(HttpMethod.GET,
                                    "/api/v1/elders/{elderId}/medical-records",
                                    "/api/v1/elders/{elderId}/medical-records/latest-sheet-metrics",
                                    "/api/v1/elders/{elderId}/medical-records/{recordId}/file",
                                    "/api/v1/elders/{elderId}/medical-records/{recordId}/sheet",
                                    "/api/v1/elders/medical-records/{recordId}/file")
                            .hasAnyRole("FAMILY_MEMBER", "ELDER", "STAFF", "MANAGER")
                            .requestMatchers(HttpMethod.POST, "/api/v1/elders/{elderId}/medical-records")
                            .hasAnyRole("FAMILY_MEMBER", "MANAGER")
                            .requestMatchers(HttpMethod.DELETE, "/api/v1/elders/{elderId}/medical-records/{recordId}")
                            .hasAnyRole("FAMILY_MEMBER", "MANAGER")
                            .requestMatchers(HttpMethod.POST, "/api/v1/elders", "/api/v1/elders/{id}/guardians")
                            .hasAnyRole("FAMILY_MEMBER", "MANAGER")
                            .requestMatchers(HttpMethod.PUT, "/api/v1/elders/{id}")
                            .hasAnyRole("FAMILY_MEMBER", "MANAGER")
                            .requestMatchers(HttpMethod.DELETE, "/api/v1/elders/{id}/guardians/{guardianId}")
                            .hasAnyRole("FAMILY_MEMBER", "MANAGER")
                            .requestMatchers(HttpMethod.PATCH, "/api/v1/elders/{id}/management").hasRole("MANAGER")
                            .requestMatchers(HttpMethod.POST, "/api/v1/smartwatches")
                            .hasRole("MANAGER")
                            .requestMatchers(HttpMethod.PATCH,
                                    "/api/v1/smartwatches/{id}/status", "/api/v1/smartwatches/{id}/thresholds")
                            .hasRole("MANAGER")
                            .requestMatchers(HttpMethod.DELETE, "/api/v1/smartwatches/{id}")
                            .hasRole("MANAGER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/device-inventory")
                            .hasAnyRole("MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.GET, "/api/v1/device-inventory/export")
                            .hasAnyRole("MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.POST, "/api/v1/device-inventory", "/api/v1/device-inventory/import")
                            .hasAnyRole("MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.PUT, "/api/v1/device-inventory/{id}")
                            .hasAnyRole("MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.DELETE, "/api/v1/device-inventory/{id}")
                            .hasAnyRole("MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.GET, "/api/v1/device-returns")
                            .hasAnyRole("MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.POST, "/api/v1/device-returns", "/api/v1/device-returns/{id}/refund")
                            .hasAnyRole("MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.PUT, "/api/v1/device-returns/{id}/inspect")
                            .hasAnyRole("MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.GET, "/api/v1/device-packages/policy")
                            .hasAnyRole("ADMIN", "MANAGER", "FAMILY_MEMBER")
                            .requestMatchers(HttpMethod.PUT, "/api/v1/device-packages/policy")
                            .hasRole("ADMIN")
                            .requestMatchers(HttpMethod.POST, "/api/v1/device-packages/depreciation-preview")
                            .hasAnyRole("ADMIN", "MANAGER", "FAMILY_MEMBER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/transactions/my", "/api/v1/notifications/my", "/api/v1/package-cancel-requests/my")
                            .hasAnyRole("FAMILY_MEMBER", "ELDER")
                            .requestMatchers(HttpMethod.POST, "/api/v1/notifications/read-all", "/api/v1/package-cancel-requests")
                            .hasAnyRole("FAMILY_MEMBER", "ELDER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/package-cancel-requests")
                            .hasAnyRole("STAFF", "MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.POST, "/api/v1/package-cancel-requests/{id}/resolve")
                            .hasAnyRole("STAFF", "MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.GET, "/api/v1/manager/revenue")
                            .hasAnyRole("MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.POST, "/api/v1/manager/revenue/transactions")
                            .hasAnyRole("MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.PATCH, "/api/v1/manager/revenue/transactions/{id}/status")
                            .hasAnyRole("MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.POST, "/api/v1/device-packages/purchase")
                            .hasAnyRole("FAMILY_MEMBER", "MANAGER")
                            .requestMatchers(HttpMethod.DELETE, "/api/v1/device-packages/{elderId}")
                            .hasAnyRole("FAMILY_MEMBER", "MANAGER")
                            .requestMatchers(HttpMethod.POST, "/api/v1/vital-records/sync", "/api/v1/vital-records/batch")
                            .hasAnyRole("FAMILY_MEMBER", "ELDER", "STAFF", "MANAGER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/vital-records/digest")
                            .hasAnyRole("FAMILY_MEMBER", "ELDER", "STAFF", "MANAGER")
                            .requestMatchers(HttpMethod.GET,
                                    "/api/v1/monitoring-config/hospitals",
                                    "/api/v1/monitoring-config/hospitals/{hospitalCode}")
                            .hasAnyRole("ADMIN", "MANAGER", "STAFF")
                            .requestMatchers(HttpMethod.PUT, "/api/v1/monitoring-config/hospitals/{hospitalCode}")
                            .hasAnyRole("ADMIN", "MANAGER")
                            .requestMatchers(HttpMethod.GET,
                                    "/api/v1/monitoring-config/elders/{elderId}",
                                    "/api/v1/watch/config")
                            .hasAnyRole("FAMILY_MEMBER", "ELDER", "STAFF", "MANAGER", "ADMIN")
                            .requestMatchers(HttpMethod.PUT, "/api/v1/monitoring-config/elders/{elderId}")
                            .hasAnyRole("ADMIN", "MANAGER", "STAFF")
                            .requestMatchers(HttpMethod.GET, "/api/v1/emergency-alerts/stream")
                            .hasAnyRole("STAFF", "MANAGER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/emergency-alerts/watch/pending-verification")
                            .hasAnyRole("FAMILY_MEMBER", "ELDER", "STAFF", "MANAGER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/emergency-alerts", "/api/v1/emergency-alerts/{id}")
                            .hasAnyRole("FAMILY_MEMBER", "ELDER", "STAFF", "MANAGER")
                            .requestMatchers(HttpMethod.POST, "/api/v1/emergency-alerts/sos")
                            .hasAnyRole("FAMILY_MEMBER", "ELDER", "STAFF", "MANAGER")
                            .requestMatchers(HttpMethod.POST, "/api/v1/emergency-alerts/{id}/verify-voice",
                                    "/api/v1/emergency-alerts/{id}/dispatch")
                            .hasRole("STAFF")
                            .requestMatchers(HttpMethod.POST, "/api/v1/emergency-alerts/{id}/verify-reply")
                            .hasAnyRole("FAMILY_MEMBER", "ELDER", "STAFF", "MANAGER")
                            .requestMatchers(HttpMethod.PATCH, "/api/v1/emergency-alerts/{id}/acknowledge")
                            .hasRole("STAFF")
                            .requestMatchers(HttpMethod.PATCH, "/api/v1/emergency-alerts/{id}/resolve")
                            .hasAnyRole("STAFF", "MANAGER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/voice-support", "/api/v1/voice-support/watch/active",
                                    "/api/v1/voice-support/{id}", "/api/v1/voice-support/messages/{messageId}/audio")
                            .hasAnyRole("FAMILY_MEMBER", "ELDER", "STAFF", "MANAGER")
                            .requestMatchers(HttpMethod.POST, "/api/v1/voice-support/request",
                                    "/api/v1/voice-support/{id}/messages", "/api/v1/voice-support/{id}/voice")
                            .hasAnyRole("FAMILY_MEMBER", "ELDER", "STAFF", "MANAGER")
                            .requestMatchers(HttpMethod.PATCH, "/api/v1/voice-support/{id}/accept")
                            .hasRole("STAFF")
                            .requestMatchers(HttpMethod.POST, "/api/v1/voice-support/{id}/escalate")
                            .hasRole("STAFF")
                            .requestMatchers(HttpMethod.PATCH, "/api/v1/voice-support/{id}/end")
                            .hasAnyRole("FAMILY_MEMBER", "ELDER", "STAFF", "MANAGER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/service-requests/watch/rejections").hasRole("ELDER")
                            .requestMatchers(HttpMethod.PUT, "/api/v1/service-requests/watch/rejections/{id}/ack").hasRole("ELDER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/service-requests/booking-catalog",
                                    "/api/v1/service-requests/care-notices",
                                    "/api/v1/service-requests/{id}/booking").hasRole("FAMILY_MEMBER")
                            .requestMatchers(HttpMethod.POST, "/api/v1/service-requests/booking").hasRole("FAMILY_MEMBER")
                            .requestMatchers("/api/v1/service-requests/{id}/booking/**").hasRole("FAMILY_MEMBER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/service-requests/{id}").hasRole("FAMILY_MEMBER")
                            .requestMatchers(HttpMethod.PUT, "/api/v1/service-requests/{id}/decision").hasRole("FAMILY_MEMBER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/service-requests")
                            .hasAnyRole("FAMILY_MEMBER", "MANAGER", "CAREGIVER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/feedbacks", "/api/v1/feedbacks/archive-sheet", "/api/v1/feedbacks/{id}")
                            .hasAnyRole("ADMIN", "MANAGER")
                            .requestMatchers(HttpMethod.POST, "/api/v1/feedbacks")
                            .hasAnyRole("FAMILY_MEMBER", "CAREGIVER", "STAFF")
                            .requestMatchers(HttpMethod.PATCH, "/api/v1/feedbacks/{id}/acknowledge")
                            .hasAnyRole("ADMIN", "MANAGER")
                            .requestMatchers(HttpMethod.DELETE, "/api/v1/feedbacks/{id}")
                            .hasAnyRole("ADMIN", "MANAGER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/device-requests")
                            .hasAnyRole("ADMIN", "FAMILY_MEMBER")
                            .requestMatchers(HttpMethod.POST, "/api/v1/device-requests")
                            .hasRole("FAMILY_MEMBER")
                            .requestMatchers(HttpMethod.DELETE, "/api/v1/device-requests/{id}")
                            .hasRole("ADMIN")
                            .requestMatchers(HttpMethod.GET,
                                    "/api/v1/server-maintenances",
                                    "/api/v1/server-maintenances/health",
                                    "/api/v1/server-maintenances/backups",
                                    "/api/v1/server-maintenances/{id}").hasRole("ADMIN")
                            .requestMatchers(HttpMethod.POST,
                                    "/api/v1/server-maintenances",
                                    "/api/v1/server-maintenances/backups",
                                    "/api/v1/server-maintenances/backups/{id}/restore").hasRole("ADMIN")
                            .requestMatchers(HttpMethod.GET,
                                    "/api/v1/companion/elders/{elderId}/options",
                                    "/api/v1/companion/elders/{elderId}/settings",
                                    "/api/v1/companion/elders/{elderId}/sessions",
                                    "/api/v1/watch/companion/bootstrap")
                            .hasAnyRole("FAMILY_MEMBER", "ELDER", "STAFF", "MANAGER")
                            .requestMatchers(HttpMethod.PUT, "/api/v1/companion/elders/{elderId}/settings")
                            .hasAnyRole("FAMILY_MEMBER", "MANAGER")
                            .requestMatchers(HttpMethod.POST, "/api/v1/companion/elders/{elderId}/settings/preview")
                            .hasAnyRole("FAMILY_MEMBER", "MANAGER")
                            .requestMatchers(HttpMethod.POST,
                                    "/api/v1/watch/companion/sessions",
                                    "/api/v1/watch/companion/sessions/{sessionId}/turns/voice",
                                    "/api/v1/watch/companion/transcribe",
                                    "/api/v1/watch/companion/sessions/{sessionId}/end")
                            .hasAnyRole("FAMILY_MEMBER", "ELDER", "STAFF", "MANAGER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/reminders", "/api/v1/reminders/{id}")
                            .hasAnyRole("FAMILY_MEMBER", "STAFF", "MANAGER")
                            .requestMatchers(HttpMethod.POST, "/api/v1/reminders", "/api/v1/reminders/{id}/trigger-now")
                            .hasAnyRole("FAMILY_MEMBER", "MANAGER")
                            .requestMatchers(HttpMethod.PUT, "/api/v1/reminders/{id}")
                            .hasAnyRole("FAMILY_MEMBER", "MANAGER")
                            .requestMatchers(HttpMethod.PATCH, "/api/v1/reminders/{id}/toggle")
                            .hasAnyRole("FAMILY_MEMBER", "MANAGER")
                            .requestMatchers(HttpMethod.DELETE, "/api/v1/reminders/{id}")
                            .hasAnyRole("FAMILY_MEMBER", "MANAGER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/watch/reminders", "/api/v1/watch/reminders/due")
                            .hasAnyRole("FAMILY_MEMBER", "ELDER", "STAFF", "MANAGER")
                            .requestMatchers(HttpMethod.POST, "/api/v1/watch/reminders/{id}/ack")
                            .hasAnyRole("FAMILY_MEMBER", "ELDER", "STAFF", "MANAGER")
                            .requestMatchers("/api/v1/admin/ai/**")
                            .hasRole("ADMIN")
                            .requestMatchers("/api/v1/manager/service-coordination/**").hasRole("MANAGER")
                            .anyRequest().denyAll();
                })
                .addFilterBefore(new JwtAuthenticationFilter(tokens, users, entryPoint, tokenRevocations.getIfAvailable()),
                        UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    AuthenticationManager authenticationManager(CustomUserDetailsService users, PasswordEncoder encoder) {
        var provider = new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(encoder);
        return new ProviderManager(provider);
    }

    @Bean
    UrlBasedCorsConfigurationSource corsConfigurationSource(
            @Value("${carenest.cors.allowed-origins}") String origins,
            Environment environment) {
        var config = new CorsConfiguration();
        List<String> allowed = Arrays.stream(origins.split(",")).map(String::trim)
                .filter(origin -> !origin.isEmpty()).toList();
        if (environment.acceptsProfiles(Profiles.of("prod"))) {
            config.setAllowedOrigins(allowed);
        } else {
            // Môi trường local/dev: cho phép cả React Web (:5173) và Flutter Web (localhost:<port ngẫu nhiên>)
            var patterns = new LinkedHashSet<String>(allowed);
            patterns.add("http://localhost:*");
            patterns.add("http://127.0.0.1:*");
            config.setAllowedOriginPatterns(List.copyOf(patterns));
        }
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "Cache-Control"));
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/v1/**", config);
        return source;
    }
}
