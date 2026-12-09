package com.carenest.backend.repository;

import com.carenest.backend.entity.VerificationQuestionTemplate;
import com.carenest.backend.enums.AlertTriggerSource;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VerificationQuestionTemplateRepository extends JpaRepository<VerificationQuestionTemplate, String> {
    List<VerificationQuestionTemplate> findAllByOrderByTriggerSourceAscSortOrderAscCreatedAtAsc();
    List<VerificationQuestionTemplate> findByTriggerSourceOrderBySortOrderAscCreatedAtAsc(AlertTriggerSource triggerSource);
    List<VerificationQuestionTemplate> findByIsActiveTrueOrderByTriggerSourceAscSortOrderAscCreatedAtAsc();
    List<VerificationQuestionTemplate> findByTriggerSourceAndIsActiveTrueOrderBySortOrderAscCreatedAtAsc(
            AlertTriggerSource triggerSource);
}
