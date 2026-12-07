package com.carenest.backend.module.companion.repository;

import com.carenest.backend.module.companion.entity.AiPromptTemplate;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface AiPromptTemplateRepository extends JpaRepository<AiPromptTemplate, String> {
    List<AiPromptTemplate> findByStatus(String status);
    Optional<AiPromptTemplate> findFirstByIsDefaultTrueAndStatus(String status);
}
