package com.carenest.backend.controller;

import com.carenest.backend.dto.request.SmartwatchLinkRequest;
import com.carenest.backend.dto.request.SmartwatchStatusUpdateRequest;
import com.carenest.backend.dto.request.SmartwatchThresholdRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.SmartwatchResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.SmartwatchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/smartwatches")
@Tag(name = "Smartwatch")
@SecurityRequirement(name = "bearerAuth")
public class SmartwatchController {
    private static final String UUID_REGEX = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
    private final SmartwatchService service;

    @GetMapping
    @Operation(summary = "List linked smartwatches for an elder")
    public ApiResponse<PageResponse<SmartwatchResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam @Pattern(regexp = UUID_REGEX) String elderId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.list(actor, elderId, page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get smartwatch linkage, status, and thresholds by id")
    public ApiResponse<SmartwatchResponse> get(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(service.get(actor, id));
    }

    @PostMapping
    @Operation(summary = "Link a smartwatch to an elder profile (UC-08)")
    public ApiResponse<SmartwatchResponse> link(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody SmartwatchLinkRequest request) {
        return ApiResponse.ok(service.link(actor, request));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Update smartwatch connection and battery status (UC-08)")
    public ApiResponse<SmartwatchResponse> updateStatus(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody SmartwatchStatusUpdateRequest request) {
        return ApiResponse.ok(service.updateStatus(actor, id, request));
    }

    @PatchMapping("/{id}/thresholds")
    @Operation(summary = "Configure smartwatch health alert thresholds (UC-13)")
    public ApiResponse<SmartwatchResponse> updateThresholds(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody SmartwatchThresholdRequest request) {
        return ApiResponse.ok(service.updateThresholds(actor, id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Unlink a smartwatch from an elder profile (UC-08)")
    public ApiResponse<Void> unlink(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        service.unlink(actor, id);
        return ApiResponse.ok(null);
    }
}
