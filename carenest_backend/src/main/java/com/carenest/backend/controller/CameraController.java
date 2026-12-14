package com.carenest.backend.controller;

import com.carenest.backend.dto.request.CameraLinkRequest;
import com.carenest.backend.dto.request.CameraStatusUpdateRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.CameraMonitorInfoResponse;
import com.carenest.backend.dto.response.CameraResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CameraService;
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
@RequestMapping("/api/v1/cameras")
@Tag(name = "Camera")
@SecurityRequirement(name = "bearerAuth")
public class CameraController {
    private static final String UUID_REGEX = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
    private final CameraService service;

    @GetMapping
    @Operation(summary = "List linked cameras for an elder")
    public ApiResponse<PageResponse<CameraResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam @Pattern(regexp = UUID_REGEX) String elderId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.list(actor, elderId, page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get linked camera metadata by id")
    public ApiResponse<CameraResponse> get(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(service.get(actor, id));
    }

    @GetMapping("/{id}/monitor-info")
    @Operation(summary = "Get full elder, family, device serial, and vital info linked to this camera for Staff monitoring")
    public ApiResponse<CameraMonitorInfoResponse> getMonitorInfo(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(service.getMonitorInfo(actor, id));
    }

    @GetMapping("/serial/{serialNumber}/monitor-info")
    @Operation(summary = "Get full elder, family, device serial, and vital info by camera serial number")
    public ApiResponse<CameraMonitorInfoResponse> getMonitorInfoBySerial(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String serialNumber) {
        return ApiResponse.ok(service.getMonitorInfoBySerial(actor, serialNumber));
    }

    @PostMapping
    @Operation(summary = "Link an AI camera to an elder profile (UC-08)")
    public ApiResponse<CameraResponse> link(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody CameraLinkRequest request) {
        return ApiResponse.ok(service.link(actor, request));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Update camera status or stream toggles (UC-08)")
    public ApiResponse<CameraResponse> updateStatus(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody CameraStatusUpdateRequest request) {
        return ApiResponse.ok(service.updateStatus(actor, id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Unlink a camera from an elder profile (UC-08)")
    public ApiResponse<Void> unlink(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        service.unlink(actor, id);
        return ApiResponse.ok(null);
    }
}
