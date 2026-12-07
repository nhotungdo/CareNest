package com.carenest.backend.dto.response;

import com.carenest.backend.enums.FamilyLinkStatus;
import java.time.LocalDateTime;

public record FamilyLinkResponse(
        Long id,
        Long elderlyUserId,
        Long relativeUserId,
        String relationship,
        Boolean isPrimaryContact,
        FamilyLinkStatus status,
        LocalDateTime createdAt) {}
