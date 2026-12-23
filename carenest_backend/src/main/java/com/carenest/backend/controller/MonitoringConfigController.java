package com.carenest.backend.controller;

import com.carenest.backend.dto.request.ElderMonitoringOverrideRequest;
import com.carenest.backend.dto.request.HospitalMonitoringConfigRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.MonitoringPolicyDto.ElderMonitoringConfigResponse;
import com.carenest.backend.dto.response.MonitoringPolicyDto.HospitalMonitoringConfig;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.HospitalMonitoringConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
@Tag(name = "Hospital Monitoring Config")
@SecurityRequirement(name = "bearerAuth")
public class MonitoringConfigController {
    private static final String UUID_REGEX = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
    private final HospitalMonitoringConfigService service;

    @GetMapping("/monitoring-config/hospitals")
    @Operation(summary = "List configurable hospital monitoring profiles")
    public ApiResponse<List<HospitalMonitoringConfig>> listHospitals(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(service.listHospitals(actor));
    }

    @GetMapping("/monitoring-config/hospitals/{hospitalCode}")
    @Operation(summary = "Get a hospital monitoring configuration by code")
    public ApiResponse<HospitalMonitoringConfig> getHospital(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String hospitalCode) {
        return ApiResponse.ok(service.getHospital(actor, hospitalCode));
    }

    @PutMapping("/monitoring-config/hospitals/{hospitalCode}")
    @Operation(summary = "Create or update dynamic hospital monitoring policy & wake keywords")
    public ApiResponse<HospitalMonitoringConfig> upsertHospital(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String hospitalCode,
            @Valid @RequestBody HospitalMonitoringConfigRequest request) {
        return ApiResponse.ok(service.upsertHospital(actor, hospitalCode, request));
    }

    @GetMapping("/monitoring-config/elders/{elderId}")
    @Operation(summary = "Get resolved monitoring config for an elder (Hospital + Patient overrides)")
    public ApiResponse<ElderMonitoringConfigResponse> getElderConfig(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String elderId) {
        return ApiResponse.ok(service.getEffectiveElderConfig(actor, elderId));
    }

    @PutMapping("/monitoring-config/elders/{elderId}")
    @Operation(summary = "Assign hospital or customize monitoring thresholds/schedule for an elder")
    public ApiResponse<ElderMonitoringConfigResponse> updateElderOverride(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String elderId,
            @Valid @RequestBody ElderMonitoringOverrideRequest request) {
        return ApiResponse.ok(service.updateElderOverride(actor, elderId, request));
    }

    @GetMapping("/watch/config")
    @Operation(summary = "Watch bootstrap endpoint returning dynamic schedule, thresholds, and hospital wake keywords")
    public ApiResponse<ElderMonitoringConfigResponse> getWatchConfig(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam @Pattern(regexp = UUID_REGEX) String elderId) {
        return ApiResponse.ok(service.getEffectiveElderConfig(actor, elderId));
    }
}
