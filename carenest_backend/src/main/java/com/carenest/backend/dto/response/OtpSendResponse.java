package com.carenest.backend.dto.response;

public record OtpSendResponse(
        String phone,
        int expiresInSeconds,
        String message) {
}
