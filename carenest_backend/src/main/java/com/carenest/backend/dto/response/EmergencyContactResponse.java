package com.carenest.backend.dto.response;

public record EmergencyContactResponse(
        String name,
        String relationship,
        String phone,
        boolean isPrimary,
        String note) {}
