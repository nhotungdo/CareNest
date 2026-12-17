package com.carenest.backend.dto.response;

import com.carenest.backend.dto.LocationPoint;
import com.carenest.backend.enums.CaregiverDocType;
import com.carenest.backend.enums.RecruitmentStatus;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDateTime;
import java.util.List;

public record CaregiverProfileResponse(String id, String fullName, String personalBio,
        Integer experienceYears, JsonNode skills, JsonNode desiredJobs, RecruitmentStatus recruitmentStatus,
        LocalDateTime submittedAt, LocalDateTime reviewedAt, String rejectionReason,
        List<CaregiverDocType> documents, String phone, String preferredWorkArea, JsonNode specialtyGroups,
        String workAddressDetail, LocationPoint workPoint) {}
