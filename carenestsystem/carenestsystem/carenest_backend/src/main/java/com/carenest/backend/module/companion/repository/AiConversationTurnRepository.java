package com.carenest.backend.module.companion.repository;

import com.carenest.backend.module.companion.entity.AiConversationTurn;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AiConversationTurnRepository extends JpaRepository<AiConversationTurn, String> {
    List<AiConversationTurn> findBySessionIdOrderByTurnIndexAsc(String sessionId);
}
