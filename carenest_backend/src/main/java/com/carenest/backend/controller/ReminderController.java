package com.carenest.backend.controller;

import com.carenest.backend.dto.request.ReminderRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.ReminderResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ReminderService;
import com.carenest.backend.service.impl.WatchReminderDeliveryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/reminders")
@Tag(name = "Reminder (UC-25)")
@SecurityRequirement(name = "bearerAuth")
public class ReminderController {
    private static final String UUID_REGEX = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final ReminderService service;
    private final WatchReminderDeliveryService deliveryService;

    @GetMapping
    @Operation(summary = "List medication & daily reminders for an elder ordered by time")
    public ApiResponse<PageResponse<ReminderResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam @Pattern(regexp = UUID_REGEX) String elderId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ApiResponse.ok(service.list(actor, elderId, page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get reminder detail")
    public ApiResponse<ReminderResponse> get(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(service.get(actor, id));
    }

    @PostMapping
    @Operation(summary = "Create fixed medication or daily reminder schedule")
    public ResponseEntity<ApiResponse<ReminderResponse>> create(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody ReminderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.create(actor, request)));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an existing reminder schedule")
    public ApiResponse<ReminderResponse> update(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody ReminderRequest request) {
        return ApiResponse.ok(service.update(actor, id, request));
    }

    @PatchMapping("/{id}/toggle")
    @Operation(summary = "Enable or disable a reminder schedule")
    public ApiResponse<ReminderResponse> toggle(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @RequestParam boolean active) {
        return ApiResponse.ok(service.toggle(actor, id, active));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a reminder schedule")
    public ApiResponse<Void> delete(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        service.delete(actor, id);
        return ApiResponse.ok(null);
    }

    @PostMapping("/{id}/trigger-now")
    @Operation(summary = "Queue immediate voice delivery on smartwatch for live test/demo (UC-26)")
    public ApiResponse<ReminderResponse> triggerNow(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(deliveryService.triggerNow(actor, id));
    }
}
