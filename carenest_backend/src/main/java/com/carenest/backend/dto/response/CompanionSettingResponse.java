package com.carenest.backend.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;

public record CompanionSettingResponse(
        String id,
        String elderId,
        String promptTemplateId,
        String voiceProfileId,
        String companionName,
        String elderHonorific,
        String aiSelfPronoun,
        BigDecimal speechRate,
        Integer volumeLevel,
        String micSensitivity,
        Boolean wakeWordEnabled,
        LocalTime quietHoursStart,
        LocalTime quietHoursEnd,
        String customFamilyInstructions,
        Boolean autoEscalateDistress,
        Integer configVersion,
        LocalDateTime updatedAt) {}
