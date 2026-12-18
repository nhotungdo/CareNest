package com.carenest.backend.controller;

import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.ServiceRequestResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ServiceRequestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/service-requests")
@Tag(name = "Service Request")
@SecurityRequirement(name = "bearerAuth")
public class ServiceRequestController {
    private final ServiceRequestService service;

    public record ReviewInput(@NotNull @PositiveOrZero Long version, @NotNull ServiceRequestService.Decision decision,
            @Size(max = 500) String reason, LocalDateTime startsAt) {}

    @GetMapping("/{id}")
    public ApiResponse<ServiceRequestService.Draft> detail(@AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String id) {
        return ApiResponse.ok(service.detail(actor, id));
    }

    @PutMapping("/{id}/decision")
    public ApiResponse<ServiceRequestService.Draft> decide(@AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String id, @Valid @RequestBody ReviewInput input) {
        return ApiResponse.ok(service.decide(actor, id, input.version(), input.decision(), input.reason(),
                input.startsAt()));
    }

    @GetMapping("/watch/rejections")
    public ApiResponse<List<ServiceRequestService.RejectionNotice>> rejections(
            @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(service.rejections(actor));
    }

    @PutMapping("/watch/rejections/{id}/ack")
    public ApiResponse<Void> acknowledgeRejection(
            @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String id,
            @RequestParam(required = false) String noticeType) {
        service.acknowledgeRejection(actor, id, noticeType);
        return ApiResponse.ok(null);
    }

    @GetMapping
    @Operation(summary = "List scoped records")
    public ApiResponse<PageResponse<ServiceRequestResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "false") boolean pendingFirst) {
        return ApiResponse.ok(service.list(actor, page, size, pendingFirst));
    }
}
