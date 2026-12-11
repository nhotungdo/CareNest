package com.carenest.backend.controller;

import com.carenest.backend.dto.request.PackagePurchaseRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.DeviceInventorySummaryResponse;
import com.carenest.backend.dto.response.PackagePurchaseResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.DevicePackageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
@Tag(name = "Device Inventory & Package")
@SecurityRequirement(name = "bearerAuth")
public class DeviceInventoryController {
    private final DevicePackageService service;

    @GetMapping("/device-inventory")
    @Operation(summary = "List pre-provisioned center device inventory (20 cameras & 20 smartwatches)")
    public ApiResponse<DeviceInventorySummaryResponse> getInventory(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(service.getInventorySummary(actor));
    }

    @PostMapping("/device-packages/purchase")
    @Operation(summary = "Purchase service package: randomly allocate in-stock devices and auto-link to elder")
    public ApiResponse<PackagePurchaseResponse> purchasePackage(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody PackagePurchaseRequest request) {
        return ApiResponse.ok(service.purchasePackage(actor, request));
    }

    @DeleteMapping("/device-packages/{elderId}")
    @Operation(summary = "Cancel service package and recall all linked devices back to inventory")
    public ApiResponse<Void> cancelPackage(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String elderId) {
        service.cancelPackage(actor, elderId);
        return ApiResponse.ok(null);
    }
}
