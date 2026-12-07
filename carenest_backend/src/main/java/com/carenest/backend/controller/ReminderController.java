package com.carenest.backend.controller;

import com.carenest.backend.dto.request.ReminderRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.ReminderResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ReminderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/reminders")
@Tag(name = "Reminder")
@SecurityRequirement(name = "bearerAuth")
public class ReminderController {
    private final ReminderService service;

    @GetMapping("/{id}")
    @Operation(summary = "Scaffold for a future scoped read", description = "Access is denied until resource-level authorization is implemented.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied")
    public ApiResponse<ReminderResponse> get(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String id) {
        return ApiResponse.ok(service.get(actor, id));
    }

    @PostMapping
    @Operation(summary = "Scaffold for reminder creation",
            description = "Access is denied until reminder authorization and consistency checks are implemented.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied")
    public ApiResponse<ReminderResponse> create(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody ReminderRequest request) {
        return ApiResponse.ok(service.create(actor, request));
    }
}
