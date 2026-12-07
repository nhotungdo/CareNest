package com.carenest.backend.module.companion.repository;

import com.carenest.backend.module.companion.entity.AiCompanionSession;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AiCompanionSessionRepository extends JpaRepository<AiCompanionSession, String> {
    List<AiCompanionSession> findByElderIdOrderByStartedAtDesc(String elderId);
}
