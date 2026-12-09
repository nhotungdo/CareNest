package com.carenest.backend.dto.response;

import java.math.BigDecimal;

public record VoiceProfileResponse(
        String id,
        String code,
        String displayName,
        String languageCode,
        String region,
        String gender,
        String providerVoiceId,
        BigDecimal defaultSpeechRate,
        Boolean isActive) {}
