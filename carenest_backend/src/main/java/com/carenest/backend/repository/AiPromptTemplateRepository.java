package com.carenest.backend.repository;

import com.carenest.backend.entity.AiPromptTemplate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiPromptTemplateRepository extends JpaRepository<AiPromptTemplate, String> {
    List<AiPromptTemplate> findByStatus(String status);
    Optional<AiPromptTemplate> findFirstByIsDefaultTrueAndStatus(String status);
}
