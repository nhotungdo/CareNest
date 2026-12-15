package com.carenest.backend.dto.response;

import java.time.LocalDateTime;

public record ApiKeyRuntimeStatusResponse(
        String provider,
        String envVarName,
        String source,
        String maskedKey,
        String activeKeyId,
        String activeKeyName,
        String lastTestStatus,
        String lastTestMessage,
        LocalDateTime lastTestedAt) {
}
