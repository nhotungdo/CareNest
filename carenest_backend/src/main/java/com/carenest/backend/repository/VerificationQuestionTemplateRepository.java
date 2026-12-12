package com.carenest.backend.repository;

import com.carenest.backend.entity.VerificationQuestionTemplate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VerificationQuestionTemplateRepository extends JpaRepository<VerificationQuestionTemplate, String> {
    List<VerificationQuestionTemplate> findAllByOrderBySortOrderAscCreatedAtAsc();
    List<VerificationQuestionTemplate> findByIsActiveTrueOrderBySortOrderAscCreatedAtAsc();
    List<VerificationQuestionTemplate> findByTriggerSourceOrderBySortOrderAscCreatedAtAsc(String triggerSource);
    List<VerificationQuestionTemplate> findByTriggerSourceAndIsActiveTrueOrderBySortOrderAscCreatedAtAsc(
            String triggerSource);
}
