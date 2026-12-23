package com.carenest.backend.dto.response;

public record PackagePurchaseResponse(
        String elderId,
        String elderName,
        String packageName,
        SmartwatchResponse smartwatch) {}
