package com.carenest.backend.dto.request;

import com.carenest.backend.enums.ElderProfileStatus;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ElderManagementRequest(
        @Size(max = 20) String localEmergencyPhone,
        @Pattern(regexp = "^$|^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$") String assignedStaffId,
        ElderProfileStatus profileStatus) {}
