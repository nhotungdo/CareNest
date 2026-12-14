package com.carenest.backend.dto.response;

public record GuardianLinkResponse(
        String id,
        String fullName,
        String phone,
        String relationship,
        boolean isPrimary) {
}
