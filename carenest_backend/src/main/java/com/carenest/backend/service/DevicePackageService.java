package com.carenest.backend.service;

import com.carenest.backend.dto.request.PackagePurchaseRequest;
import com.carenest.backend.dto.response.DeviceInventorySummaryResponse;
import com.carenest.backend.dto.response.PackagePurchaseResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface DevicePackageService {
    DeviceInventorySummaryResponse getInventorySummary(CustomUserDetails actor);

    PackagePurchaseResponse purchasePackage(CustomUserDetails actor, PackagePurchaseRequest request);

    void cancelPackage(CustomUserDetails actor, String elderId);
}
