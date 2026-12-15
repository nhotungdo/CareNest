package com.carenest.backend.dto.response;

import com.carenest.backend.enums.DeviceRequestStatus;
import com.carenest.backend.enums.DeviceRequestType;
import java.time.LocalDateTime;

public record DeviceRequestResponse(
        String id,
        String elderId,
        String elderName,
        String elderAddress,
        String familyMemberId,
        String familyMemberName,
        String familyMemberPhone,
        String contactPhone,
        DeviceRequestType deviceType,
        String issueSummary,
        String description,
        DeviceRequestStatus status,
        LocalDateTime createdAt,
        LocalDateTime resolvedAt) {}
