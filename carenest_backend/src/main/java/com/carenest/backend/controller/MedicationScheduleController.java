package com.carenest.backend.controller;

import com.carenest.backend.dto.request.MedicationScheduleRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.MedicationScheduleResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.MedicationScheduleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/medications")
@Tag(name = "Medication schedules")
@SecurityRequirement(name = "bearerAuth")
public class MedicationScheduleController {
    private final MedicationScheduleService service;

    @GetMapping
    @Operation(summary = "List medication schedules")
    public ApiResponse<PageResponse<MedicationScheduleResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam(required = false) @Positive Long userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.list(actor, userId, page, size));
    }

    @PostMapping
    @Operation(summary = "Create", description = "Authorization is pending. The route remains denied and the service placeholder returns HTTP 501 if enabled.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<MedicationScheduleResponse> create(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody MedicationScheduleRequest request) {
        return ApiResponse.ok(service.create(actor, request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update", description = "Authorization is pending. The route remains denied and the service placeholder returns HTTP 501 if enabled.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied")
    public ApiResponse<MedicationScheduleResponse> update(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Positive Long id,
            @Valid @RequestBody MedicationScheduleRequest request) {
        return ApiResponse.ok(service.update(actor, id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Remove", description = "Authorization is pending. The route remains denied and the service placeholder returns HTTP 501 if enabled.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Positive Long id) {
        service.remove(actor, id);
    }
}
