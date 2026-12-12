package com.carenest.backend.service;

import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.enums.CaregiverDesiredJob;
import com.carenest.backend.enums.CaregiverSpecialtyGroup;
import com.carenest.backend.enums.ServiceRequestStatus;
import com.carenest.backend.security.CustomUserDetails;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public interface ServiceCoordinationService {
    record ServiceInput(@NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 1000) String description,
            @NotNull @Positive @Max(1440) @Digits(integer = 4, fraction = 0) BigDecimal durationMinutes,
            @NotNull @Positive @Digits(integer = 12, fraction = 0) BigDecimal priceVnd) {}

    record NewService(@NotBlank @Pattern(regexp = "[A-Z0-9_-]{1,40}") String code,
            @NotNull CaregiverSpecialtyGroup serviceGroup,
            @NotNull Boolean active,
            @NotNull @jakarta.validation.Valid ServiceInput service) {}

    record ServiceStatus(@NotNull Boolean active) {}

    record ServiceItem(String id, String code, String name, String description,
            int durationMinutes, long priceVnd, String requiredSkill,
            CaregiverDesiredJob preferredJob, boolean active, CaregiverSpecialtyGroup serviceGroup) {}

    record CatalogPage(List<ServiceItem> items, int page, int size, long totalElements, int totalPages,
            long activeCount, long inactiveCount) {
        public CatalogPage(PageResponse<ServiceItem> data, long activeCount, long inactiveCount) {
            this(data.items(), data.page(), data.size(), data.totalElements(), data.totalPages(),
                    activeCount, inactiveCount);
        }
    }

    record Job(String id, String serviceName, String elderName, String familyMemberName, LocalDateTime startsAt,
            LocalDateTime endsAt, Long priceVnd, ServiceRequestStatus status,
            String caregiverName, LocalDateTime assignedAt, String blockingReason,
            com.carenest.backend.entity.ServiceRequest.MatchingState matchingState, String matchingReason) {}

    record Candidate(String id, String fullName, String preferredWorkArea, boolean prefersService) {}
    record AssignmentInput(@NotBlank @Size(max = 36) String caregiverId) {}

    CatalogPage catalog(String search, CaregiverSpecialtyGroup serviceGroup, Boolean active, int page, int size);
    ServiceItem detail(String id);
    ServiceItem create(NewService input);
    ServiceItem update(String id, ServiceInput input);
    ServiceItem setStatus(String id, ServiceStatus input);
    PageResponse<Job> jobs(CustomUserDetails actor, String search, int page, int size);
    List<Candidate> candidates(CustomUserDetails actor, String id);
    Job assign(CustomUserDetails actor, String id, AssignmentInput input);
}
