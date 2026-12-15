package com.carenest.backend.service;

import com.carenest.backend.dto.request.DeviceInventoryImportRequest;
import com.carenest.backend.dto.request.DeviceInventoryUpsertRequest;
import com.carenest.backend.dto.request.PackagePurchaseRequest;
import com.carenest.backend.dto.response.DeviceInventoryImportResponse;
import com.carenest.backend.dto.response.DeviceInventoryResponse;
import com.carenest.backend.dto.response.DeviceInventorySummaryResponse;
import com.carenest.backend.dto.response.PackagePurchaseResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface DevicePackageService {
    DeviceInventorySummaryResponse getInventorySummary(CustomUserDetails actor);

    DeviceInventoryResponse createInventoryItem(CustomUserDetails actor, DeviceInventoryUpsertRequest request);

    DeviceInventoryResponse updateInventoryItem(CustomUserDetails actor, String id, DeviceInventoryUpsertRequest request);

    void deleteInventoryItem(CustomUserDetails actor, String id);

    DeviceInventoryImportResponse importInventory(CustomUserDetails actor, DeviceInventoryImportRequest request);

    PackagePurchaseResponse purchasePackage(CustomUserDetails actor, PackagePurchaseRequest request);

    void cancelPackage(CustomUserDetails actor, String elderId);
}
