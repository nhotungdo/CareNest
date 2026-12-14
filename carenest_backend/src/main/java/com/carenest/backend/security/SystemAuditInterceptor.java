package com.carenest.backend.security;

import com.carenest.backend.entity.SystemAuditLog;
import com.carenest.backend.repository.SystemAuditLogRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Slf4j
@Component
public class SystemAuditInterceptor implements HandlerInterceptor {
    private static final Set<String> TRACKED_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    @Autowired(required = false)
    private SystemAuditLogRepository auditLogRepository;

    @Override
    public void afterCompletion(
            HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        if (auditLogRepository == null) {
            return;
        }
        String method = request.getMethod();
        String uri = request.getRequestURI();
        if (uri == null || !uri.startsWith("/api/v1/") || !TRACKED_METHODS.contains(method)) {
            return;
        }

        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            CustomUserDetails actor = (auth != null && auth.getPrincipal() instanceof CustomUserDetails details)
                    ? details
                    : null;

            SystemAuditLog entry = new SystemAuditLog();
            if (actor != null) {
                entry.setActorId(actor.id());
                entry.setActorRole(actor.role() != null ? actor.role().name() : "UNKNOWN");
                entry.setActorName(actor.fullName() != null && !actor.fullName().isBlank()
                        ? actor.fullName()
                        : actor.getUsername());
            } else {
                entry.setActorRole("GUEST");
                entry.setActorName("Chưa đăng nhập");
            }

            entry.setHttpMethod(method);
            entry.setEndpoint(uri.length() > 255 ? uri.substring(0, 255) : uri);
            entry.setStatusCode(response.getStatus());
            entry.setIpAddress(extractClientIp(request));

            String[] segments = uri.substring("/api/v1/".length()).split("/");
            String resourceType = segments.length > 0 ? segments[0] : "system";
            String resourceId = extractUuidSegment(segments);
            entry.setResourceType(resourceType);
            entry.setResourceId(resourceId);
            entry.setAction(resolveActionLabel(method, uri, resourceType));
            entry.setDetails(method + " " + uri + " -> HTTP " + response.getStatus());

            auditLogRepository.save(entry);
        } catch (Exception loggingEx) {
            log.debug("Failed to record system audit log for {} {}", method, uri, loggingEx);
        }
    }

    private String extractClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private String extractUuidSegment(String[] segments) {
        for (String seg : segments) {
            if (seg.matches("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")) {
                return seg;
            }
        }
        return null;
    }

    private String resolveActionLabel(String method, String uri, String resourceType) {
        if (uri.contains("/auth/login")) return "AUTH_LOGIN";
        if (uri.contains("/auth/register")) return "AUTH_REGISTER";
        if (uri.contains("/auth/forgot-password")) return "AUTH_FORGOT_PASSWORD";
        if (uri.contains("/auth/logout")) return "AUTH_LOGOUT";
        if (uri.contains("/admins/api-keys")) return "ADMIN_API_KEY_" + method;
        if (uri.contains("/admins/roles-permissions")) return "ADMIN_ROLE_PERMISSION_" + method;
        if (uri.contains("/admins/accounts")) return "ADMIN_ACCOUNT_" + method;
        if (uri.contains("/medical-records")) return "ELDER_MEDICAL_RECORD_" + method;
        if (uri.contains("/feedbacks")) return "FEEDBACK_" + method;
        return resourceType.toUpperCase().replace('-', '_') + "_" + method;
    }
}
