package com.carenest.backend.controller;

import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.DueReminderResponse;
import com.carenest.backend.dto.response.ReminderResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.impl.WatchReminderDeliveryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/watch/reminders")
@Tag(name = "Watch Reminder Delivery (UC-26)")
@SecurityRequirement(name = "bearerAuth")
public class WatchReminderController {
    private static final String UUID_REGEX = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final WatchReminderDeliveryService deliveryService;

    @GetMapping
    @Operation(summary = "List active reminders for smartwatch")
    public ApiResponse<List<ReminderResponse>> listActive(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam @Pattern(regexp = UUID_REGEX) String elderId) {
        return ApiResponse.ok(deliveryService.listActiveForWatch(actor, elderId));
    }

    @GetMapping("/due")
    @Operation(summary = "Fetch reminders due right now (or manually triggered) for voice playback on smartwatch")
    public ApiResponse<List<DueReminderResponse>> due(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam @Pattern(regexp = UUID_REGEX) String elderId) {
        return ApiResponse.ok(deliveryService.getDueReminders(actor, elderId));
    }

    @PostMapping("/{id}/ack")
    @Operation(summary = "Acknowledge that a voice reminder has been delivered on smartwatch")
    public ApiResponse<ReminderResponse> acknowledge(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(deliveryService.acknowledgeDelivered(actor, id));
    }
}
