package com.carenest.backend.controller;

import com.carenest.backend.dto.request.DeviceInventoryImportRequest;
import com.carenest.backend.dto.request.DeviceInventoryUpsertRequest;
import com.carenest.backend.dto.request.PackagePurchaseRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.DeviceInventoryImportResponse;
import com.carenest.backend.dto.response.DeviceInventoryResponse;
import com.carenest.backend.dto.response.DeviceInventorySummaryResponse;
import com.carenest.backend.dto.response.PackagePurchaseResponse;
import com.carenest.backend.enums.DeviceInventoryStatus;
import com.carenest.backend.enums.DeviceInventoryType;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.DevicePackageService;
import com.carenest.backend.service.impl.DeviceInventoryExcelSupport;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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

    @GetMapping(value = "/device-inventory/export", produces = DeviceInventoryExcelSupport.XLSX_CONTENT_TYPE)
    @Operation(summary = "Export device inventory to Excel (.xlsx) with system-generated UUIDs and timestamps (ADMIN)")
    public ResponseEntity<byte[]> exportInventoryExcel(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam(required = false) DeviceInventoryType deviceType,
            @RequestParam(required = false) DeviceInventoryStatus status,
            @RequestParam(required = false) List<String> serials) {
        byte[] bytes = service.exportInventoryExcel(actor, deviceType, status, serials);
        String fileName = (serials != null && !serials.isEmpty())
                ? "thiet-bi-vua-nhap-kem-id.xlsx"
                : status == DeviceInventoryStatus.ASSIGNED
                        ? "thiet-bi-da-gan-ho-so.xlsx"
                        : "danh-sach-thiet-bi-kho.xlsx";
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(DeviceInventoryExcelSupport.XLSX_CONTENT_TYPE));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(fileName)
                .build());
        return ResponseEntity.ok().headers(headers).body(bytes);
    }

    @PostMapping("/device-inventory")
    @Operation(summary = "Create a device inventory item (ADMIN)")
    public ApiResponse<DeviceInventoryResponse> createInventoryItem(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody DeviceInventoryUpsertRequest request) {
        return ApiResponse.ok(service.createInventoryItem(actor, request));
    }

    @PutMapping("/device-inventory/{id}")
    @Operation(summary = "Update a device inventory item and its assigned elder profile (ADMIN)")
    public ApiResponse<DeviceInventoryResponse> updateInventoryItem(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String id,
            @Valid @RequestBody DeviceInventoryUpsertRequest request) {
        return ApiResponse.ok(service.updateInventoryItem(actor, id, request));
    }

    @DeleteMapping("/device-inventory/{id}")
    @Operation(summary = "Delete an unassigned device inventory item (ADMIN)")
    public ApiResponse<Void> deleteInventoryItem(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String id) {
        service.deleteInventoryItem(actor, id);
        return ApiResponse.ok(null);
    }

    @PostMapping("/device-inventory/import")
    @Operation(summary = "Bulk import or update device inventory items from Excel (ADMIN)")
    public ApiResponse<DeviceInventoryImportResponse> importInventory(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody DeviceInventoryImportRequest request) {
        return ApiResponse.ok(service.importInventory(actor, request));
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
