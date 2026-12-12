package com.carenest.backend.repository;

import com.carenest.backend.entity.CaregiverAvailability;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CaregiverAvailabilityRepository extends JpaRepository<CaregiverAvailability, String> {
    List<CaregiverAvailability> findByCaregiverIdAndStartsAtLessThanAndEndsAtGreaterThanOrderByStartsAt(
            String caregiverId, LocalDateTime end, LocalDateTime start);

    Optional<CaregiverAvailability> findByIdAndCaregiverId(String id, String caregiverId);

    boolean existsByCaregiverIdAndStartsAtLessThanAndEndsAtGreaterThanAndIdNot(
            String caregiverId, LocalDateTime end, LocalDateTime start, String excludedId);
}
