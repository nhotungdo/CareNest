package com.carenest.backend.repository;

import com.carenest.backend.entity.AiCompanionSession;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiCompanionSessionRepository extends JpaRepository<AiCompanionSession, String> {
    List<AiCompanionSession> findByElderIdOrderByStartedAtDesc(String elderId);
}
