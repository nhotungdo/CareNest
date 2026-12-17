package com.carenest.backend.dto.request;

import com.carenest.backend.dto.LocationPoint;
import com.carenest.backend.enums.CaregiverDesiredJob;
import com.carenest.backend.enums.CaregiverSpecialtyGroup;
import jakarta.validation.constraints.*;
import java.util.List;

public record CaregiverProfileRequest(
        @NotBlank @Size(max = 120) String fullName,
        @Size(max = 4000) String personalBio,
        @NotNull @Min(0) @Max(100) Integer experienceYears,
        @NotEmpty @Size(max = 50) List<@NotBlank @Size(max = 120) String> skills,
        @Size(max = 10) List<@NotNull CaregiverDesiredJob> desiredJobs,
        @Size(max = 255) String preferredWorkArea,
        @Size(max = 4) List<@NotNull CaregiverSpecialtyGroup> specialtyGroups,
        @Size(max = 255) String workAddressDetail, LocationPoint workPoint) {}
