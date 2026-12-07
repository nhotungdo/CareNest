package com.carenest.backend.controller;

import com.carenest.backend.dto.request.EmergencyAlertRequest;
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
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/emergency-alerts")
@Tag(name = "Emergency alerts")
@SecurityRequirement(name = "bearerAuth")
public class EmergencyAlertController {
    private final EmergencyAlertService service;

    @GetMapping
    @Operation(summary = "List emergency alerts")
    public ApiResponse<PageResponse<EmergencyAlertResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam(required = false) @Positive Long userId,
            @RequestParam(required = false) AlertStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.list(actor, userId, status, page, size));
    }

    @PostMapping
    @Operation(summary = "Create", description = "Authorization is pending. The route remains denied and the service placeholder returns HTTP 501 if enabled.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<EmergencyAlertResponse> create(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody EmergencyAlertRequest request) {
        return ApiResponse.ok(service.create(actor, request));
    }

    @PatchMapping("/{id}/resolve")
    @Operation(summary = "Resolve an alert", description = "Authorization is pending. The route remains denied and the service placeholder returns HTTP 501 if enabled.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied")
    public ApiResponse<EmergencyAlertResponse> resolve(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Positive Long id) {
        return ApiResponse.ok(service.resolve(actor, id));
    }
}
