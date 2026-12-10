package com.carenest.backend.dto.request;

import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.ElderProfileStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public record ElderManagementRequest(
        @Size(max = 20) String localEmergencyPhone,
        @Pattern(regexp = "^$|^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$") String assignedStaffId,
        ElderProfileStatus profileStatus,
        AccountStatus accountStatus,
        @Size(max = 10) List<@Valid EmergencyContactRequest> emergencyContacts) {

    public ElderManagementRequest(
            String localEmergencyPhone,
            String assignedStaffId,
            ElderProfileStatus profileStatus) {
        this(localEmergencyPhone, assignedStaffId, profileStatus, null, null);
    }
}
