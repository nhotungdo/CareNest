package com.carenest.backend.controller;

import com.carenest.backend.dto.request.VitalBatchSyncRequest;
import com.carenest.backend.dto.request.VitalSyncRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.MonitoringPolicyDto.VitalDigestResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.VitalBatchSyncResponse;
import com.carenest.backend.dto.response.VitalRecordResponse;
import com.carenest.backend.dto.response.VitalSyncResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.VitalDigestService;
import com.carenest.backend.service.VitalRecordService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/vital-records")
@Tag(name = "Vital Record")
@SecurityRequirement(name = "bearerAuth")
public class VitalRecordController {
    private static final String UUID_REGEX = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
    private final VitalRecordService service;

    @Autowired(required = false)
    private VitalDigestService digestService;

    @GetMapping
    @Operation(summary = "List scoped records with optional time range (UC-14)")
    public ApiResponse<PageResponse<VitalRecordResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam @Pattern(regexp = UUID_REGEX) String elderId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.list(actor, elderId, from, to, page, size));
    }

    @PostMapping("/sync")
    @Operation(summary = "Sync single vital sample from smartwatch with 2-tier RED/YELLOW/GREEN triage")
    public ApiResponse<VitalSyncResponse> sync(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody VitalSyncRequest request) {
        return ApiResponse.ok(service.sync(actor, request));
    }

    @PostMapping("/batch")
    @Operation(summary = "Batch sync vital samples with idempotent clientSampleId deduplication and timestamp triage")
    public ApiResponse<VitalBatchSyncResponse> syncBatch(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody VitalBatchSyncRequest request) {
        return ApiResponse.ok(service.syncBatch(actor, request));
    }

    @GetMapping("/digest")
    @Operation(summary = "Generate or inspect periodic vital sign summary digest for an elder")
    public ApiResponse<VitalDigestResponse> digest(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam @Pattern(regexp = UUID_REGEX) String elderId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        return ApiResponse.ok(digestService == null ? null : digestService.getDigest(actor, elderId, from, to));
    }
}
