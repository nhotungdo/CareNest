package com.carenest.backend.dto.response;

import java.util.List;

public record PackagePurchaseResponse(
        String elderId,
        String elderName,
        String packageName,
        List<CameraResponse> cameras,
        SmartwatchResponse smartwatch) {}
