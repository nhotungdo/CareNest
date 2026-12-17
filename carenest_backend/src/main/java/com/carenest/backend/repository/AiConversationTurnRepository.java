package com.carenest.backend.repository;

import com.carenest.backend.entity.AiCompanionSession;
import com.carenest.backend.entity.AiConversationTurn;
import com.fasterxml.jackson.core.type.TypeReference;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class AiConversationTurnRepository {
    private static final TypeReference<List<AiConversationTurn>> LIST_TYPE = new TypeReference<>() {};

    private final AiCompanionSessionRepository sessions;

    public List<AiConversationTurn> findBySessionIdOrderByTurnIndexAsc(String sessionId) {
        AiCompanionSession session = sessions.findById(sessionId).orElse(null);
        if (session == null) return List.of();
        return readTurns(session).stream()
                .sorted(Comparator.comparingInt(t -> t.getTurnIndex() == null ? 0 : t.getTurnIndex()))
                .toList();
    }

    public AiConversationTurn save(AiConversationTurn entity) {
        if (entity.getId() == null || entity.getId().isBlank()) {
            entity.setId(UUID.randomUUID().toString());
        }
        if (entity.getCreatedAt() == null) {
            entity.setCreatedAt(LocalDateTime.now());
        }
        if (entity.getSessionId() != null) {
            sessions.findById(entity.getSessionId()).ifPresent(session -> {
                List<AiConversationTurn> list = new ArrayList<>(readTurns(session));
                list.removeIf(t -> entity.getId().equals(t.getId()));
                list.add(entity);
                session.setTurnsJson(JsonPayloadCodec.toJson(list));
                sessions.save(session);
            });
        }
        return entity;
    }

    private List<AiConversationTurn> readTurns(AiCompanionSession session) {
        String json = session.getTurnsJson();
        if (json == null || json.isBlank()) return List.of();
        try {
            List<AiConversationTurn> list = JsonPayloadCodec.mapper().readValue(json, LIST_TYPE);
            return list == null ? List.of() : list;
        } catch (Exception ex) {
            return List.of();
        }
    }
}
