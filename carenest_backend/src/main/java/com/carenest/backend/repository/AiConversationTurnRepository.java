package com.carenest.backend.repository;

import com.carenest.backend.entity.AiConversationTurn;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiConversationTurnRepository extends JpaRepository<AiConversationTurn, String> {
    List<AiConversationTurn> findBySessionIdOrderByTurnIndexAsc(String sessionId);
}
