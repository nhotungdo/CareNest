package com.carenest.backend.dto.request;

import com.carenest.backend.dto.LocationPoint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CaregiverWorkAreaRequest(
        @NotBlank @Size(max = 255) String preferredWorkArea,
        @Size(max = 255) String workAddressDetail, LocationPoint workPoint) {}
