package com.carenest.backend.dto.response;

public record AuthResponse(String accessToken, String tokenType, long expiresInMs) {}
