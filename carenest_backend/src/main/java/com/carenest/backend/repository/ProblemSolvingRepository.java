package com.carenest.backend.repository;

import com.carenest.backend.entity.ProblemSolving;
import com.carenest.backend.enums.VerificationStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProblemSolvingRepository extends JpaRepository<ProblemSolving, String> {
    Page<ProblemSolving> findByAlert_IdAndStaff_Id(String alertId, String staffId, Pageable page);
    Optional<ProblemSolving> findFirstByAlert_IdOrderBySolvedAtDesc(String alertId);
    List<ProblemSolving> findByAlert_IdOrderBySolvedAtDesc(String alertId);
    Optional<ProblemSolving> findFirstByAlert_Elder_IdAndVerificationStatusOrderByVerificationSentAtDesc(
            String elderId, VerificationStatus verificationStatus);
    List<ProblemSolving> findByVerificationStatusAndVerificationSentAtBefore(
            VerificationStatus verificationStatus, LocalDateTime cutoff);
    List<ProblemSolving> findByRemeasureRequestedTrueAndSolvedAtBetweenOrderBySolvedAtDesc(
            LocalDateTime start, LocalDateTime end);
    boolean existsByStaff_Id(String staffId);
}
