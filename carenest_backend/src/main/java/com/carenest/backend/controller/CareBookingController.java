package com.carenest.backend.controller;

import com.carenest.backend.dto.LocationPoint;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.enums.BookingPaymentMethod;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CareBookingService;
import com.carenest.backend.service.CareBookingService.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/service-requests")
@RequiredArgsConstructor
public class CareBookingController {
    private final CareBookingService service;

    public record ConfirmInput(@NotBlank @Size(max = 36) String catalogServiceId,
            @NotNull @PositiveOrZero Long version, @NotNull @Positive Long priceVnd,
            @NotNull @Min(1) @Max(1440) Integer durationMinutes, @NotNull LocalDateTime startsAt,
            @NotBlank @Size(max = 500) String address, LocationPoint servicePoint,
            BookingPaymentMethod paymentMethod) {
        public ConfirmInput(String catalogServiceId, Long version, Long priceVnd, Integer durationMinutes,
                LocalDateTime startsAt, String address, LocationPoint servicePoint) {
            this(catalogServiceId, version, priceVnd, durationMinutes, startsAt, address, servicePoint, null);
        }
    }

    public record DemoResult(@NotNull DemoOutcome outcome) {}

    @GetMapping("/matching-notices")
    public ApiResponse<List<MatchingNotice>> matchingNotices(@AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(service.matchingNotices(actor));
    }

    @GetMapping("/booking-catalog")
    public ApiResponse<List<ServiceOption>> catalog(@AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(service.catalog(actor));
    }

    private static final String PAYMENT_DEVICE_HEADER = "X-Payment-Device-Id";

    @GetMapping("/{id}/booking")
    public ApiResponse<Booking> read(@AuthenticationPrincipal CustomUserDetails actor, @PathVariable String id,
            @RequestHeader(value = PAYMENT_DEVICE_HEADER, required = false) String paymentDeviceId) {
        return ApiResponse.ok(service.read(actor, id, paymentDeviceId));
    }

    @PutMapping("/{id}/booking")
    public ApiResponse<Booking> confirm(@AuthenticationPrincipal CustomUserDetails actor, @PathVariable String id,
            @RequestHeader(value = PAYMENT_DEVICE_HEADER, required = false) String paymentDeviceId,
            @Valid @RequestBody ConfirmInput input) {
        return ApiResponse.ok(service.confirm(actor, id, new Confirmation(input.catalogServiceId(),
                input.version(), input.priceVnd(), input.durationMinutes(), input.startsAt().withNano(0),
                input.address(), input.servicePoint(), input.paymentMethod()), paymentDeviceId));
    }

    @PostMapping("/booking")
    public ApiResponse<Booking> create(@AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam @NotBlank @Size(max = 36) String elderId,
            @RequestHeader(value = PAYMENT_DEVICE_HEADER, required = false) String paymentDeviceId,
            @Valid @RequestBody ConfirmInput input) {
        return ApiResponse.ok(service.create(actor, elderId, new Confirmation(input.catalogServiceId(),
                input.version(), input.priceVnd(), input.durationMinutes(), input.startsAt().withNano(0),
                input.address(), input.servicePoint(), input.paymentMethod()), paymentDeviceId));
    }

    @PostMapping("/{id}/booking/payment-attempts")
    public ApiResponse<Booking> retry(@AuthenticationPrincipal CustomUserDetails actor, @PathVariable String id,
            @RequestHeader(value = PAYMENT_DEVICE_HEADER, required = false) String paymentDeviceId) {
        return ApiResponse.ok(service.retry(actor, id, paymentDeviceId));
    }

    @PutMapping("/{id}/booking/payment-attempts/{attemptId}/demo-result")
    public ApiResponse<Booking> resolve(@AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String id, @PathVariable String attemptId,
            @RequestHeader(value = PAYMENT_DEVICE_HEADER, required = false) String paymentDeviceId,
            @Valid @RequestBody DemoResult result) {
        return ApiResponse.ok(service.resolveDemo(actor, id, attemptId, result.outcome(), paymentDeviceId));
    }
}
