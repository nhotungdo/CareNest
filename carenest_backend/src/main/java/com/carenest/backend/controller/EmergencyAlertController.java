package com.carenest.backend.controller;

import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.EmergencyAlertResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.EmergencyAlertService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/emergency-alerts")
@Tag(name = "Emergency Alert")
@SecurityRequirement(name = "bearerAuth")
public class EmergencyAlertController {
    private final EmergencyAlertService service;

    @GetMapping
    @Operation(summary = "List scoped records")
    public ApiResponse<PageResponse<EmergencyAlertResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String elderId,
            @RequestParam(required = false) AlertStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.list(actor, elderId, status, page, size));
    }

    @PatchMapping("/{id}/resolve")
    @Operation(summary = "Resolve an emergency alert")
    public ApiResponse<EmergencyAlertResponse> resolve(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String id) {
        return ApiResponse.ok(service.resolve(actor, id));
    }
}
