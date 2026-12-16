package com.carenest.backend.controller;

import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.DeviceReturnInspectionService;
import com.carenest.backend.service.DeviceReturnInspectionService.CreatePackageCancelRequest;
import com.carenest.backend.service.DeviceReturnInspectionService.CreateReturnRequest;
import com.carenest.backend.service.DeviceReturnInspectionService.InspectReturnRequest;
import com.carenest.backend.service.DeviceReturnInspectionService.PackageCancelRequestView;
import com.carenest.backend.service.DeviceReturnInspectionService.ResolvePackageCancelRequest;
import com.carenest.backend.service.DeviceReturnInspectionService.ReturnInspectionSummaryResponse;
import com.carenest.backend.service.DeviceReturnInspectionService.ReturnInspectionView;
import com.carenest.backend.service.DeviceReturnInspectionService.UserNotificationView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
@Tag(name = "Device Condition & Return Inspection")
@SecurityRequirement(name = "bearerAuth")
public class DeviceReturnInspectionController {
    private static final String UUID_REGEX = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final DeviceReturnInspectionService service;

    @GetMapping("/device-returns")
    @Operation(summary = "List device return inspection tickets for Manager/Admin")
    public ApiResponse<ReturnInspectionSummaryResponse> list(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(service.listInspections(actor));
    }

    @PostMapping("/device-returns")
    @Operation(summary = "Create a device return inspection ticket by recalling elder devices")
    public ApiResponse<ReturnInspectionView> create(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestBody CreateReturnRequest request) {
        return ApiResponse.ok(service.createReturnRequest(actor, request));
    }

    @PutMapping("/device-returns/{id}/inspect")
    @Operation(summary = "Inspect returned device quantity & condition, auto-calculate deductions from package policy")
    public ApiResponse<ReturnInspectionView> inspect(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @RequestBody InspectReturnRequest request) {
        return ApiResponse.ok(service.inspectReturn(actor, id, request));
    }

    @PostMapping("/device-returns/{id}/refund")
    @Operation(summary = "Approve refund after verifying complete quantity and condition check")
    public ApiResponse<ReturnInspectionView> refund(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(service.completeRefund(actor, id));
    }

    @GetMapping("/notifications/my")
    @Operation(summary = "List in-app notifications (refunds, payments) for Family Member or Elder")
    public ApiResponse<List<UserNotificationView>> listMyNotifications(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(service.listMyNotifications(actor));
    }

    @PostMapping("/notifications/read-all")
    @Operation(summary = "Mark all in-app notifications as read for Family Member or Elder")
    public ApiResponse<Void> markMyNotificationsRead(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        service.markMyNotificationsRead(actor);
        return ApiResponse.ok(null);
    }

    @PostMapping("/package-cancel-requests")
    @Operation(summary = "Submit a 24-month package cancellation request pending retention call")
    public ApiResponse<PackageCancelRequestView> requestPackageCancel(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestBody CreatePackageCancelRequest request) {
        return ApiResponse.ok(service.requestPackageCancellation(actor, request));
    }

    @GetMapping("/package-cancel-requests/my")
    @Operation(summary = "List my package cancellation requests")
    public ApiResponse<List<PackageCancelRequestView>> listMyPackageCancelRequests(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(service.listMyPackageCancelRequests(actor));
    }

    @GetMapping("/package-cancel-requests")
    @Operation(summary = "List all 24-month package cancellation requests for Staff/Manager")
    public ApiResponse<List<PackageCancelRequestView>> listAllPackageCancelRequests(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(service.listAllPackageCancelRequests(actor));
    }

    @PostMapping("/package-cancel-requests/{id}/resolve")
    @Operation(summary = "Resolve retention call outcome: RETAINED or APPROVE_CANCEL")
    public ApiResponse<PackageCancelRequestView> resolvePackageCancelRequest(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @RequestBody ResolvePackageCancelRequest request) {
        return ApiResponse.ok(service.resolvePackageCancelRequest(actor, id, request));
    }
}
