package com.carenest.backend.controller;

import com.carenest.backend.dto.request.UpdateCaregiverRecruitmentRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.CaregiverResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CaregiverService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/caregivers")
@Tag(name = "Caregiver")
@SecurityRequirement(name = "bearerAuth")
public class CaregiverController {
    private final CaregiverService service;

    @GetMapping
    @Operation(summary = "List caregiver profiles")
    public ApiResponse<PageResponse<CaregiverResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam(required = false) RecruitmentStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.list(actor, status, page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Read own account")
    public ApiResponse<CaregiverResponse> get(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String id) {
        return ApiResponse.ok(service.get(actor, id));
    }

    @PatchMapping("/{id}/recruitment")
    @Operation(summary = "Approve or reject caregiver recruitment")
    public ApiResponse<CaregiverResponse> updateRecruitment(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String id,
            @Valid @RequestBody UpdateCaregiverRecruitmentRequest request) {
        return ApiResponse.ok(service.updateRecruitment(actor, id, request.status()));
    }
}
