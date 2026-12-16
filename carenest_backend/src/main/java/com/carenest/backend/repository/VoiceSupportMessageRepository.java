package com.carenest.backend.repository;

import com.carenest.backend.entity.VoiceSupportMessage;
import com.carenest.backend.entity.VoiceSupportSession;
import com.carenest.backend.enums.VoiceMessageSenderRole;
import com.fasterxml.jackson.core.type.TypeReference;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class VoiceSupportMessageRepository {
    private static final TypeReference<List<MessageRecord>> LIST_TYPE = new TypeReference<>() {};

    private record MessageRecord(
            String id,
            VoiceMessageSenderRole senderRole,
            String senderName,
            String messageText,
            Integer audioDurationSec,
            String audioStoragePath,
            String audioMimeType,
            Integer audioSizeBytes,
            LocalDateTime createdAt) {}

    private final VoiceSupportSessionRepository sessions;

    public List<VoiceSupportMessage> findBySession_IdOrderByCreatedAtAsc(String sessionId) {
        VoiceSupportSession session = sessions.findById(sessionId).orElse(null);
        if (session == null) return List.of();
        return readRecords(session).stream()
                .map(r -> toEntity(r, session))
                .sorted(Comparator.comparing(
                        (VoiceSupportMessage m) -> m.getCreatedAt() == null ? LocalDateTime.MIN : m.getCreatedAt()
                ))
                .toList();
    }

    public Optional<VoiceSupportMessage> findById(String id) {
        if (id == null) return Optional.empty();
        for (VoiceSupportSession s : sessions.findAll()) {
            for (MessageRecord r : readRecords(s)) {
                if (id.equals(r.id())) {
                    return Optional.of(toEntity(r, s));
                }
            }
        }
        return Optional.empty();
    }

    public VoiceSupportMessage save(VoiceSupportMessage entity) {
        if (entity.getId() == null || entity.getId().isBlank()) {
            entity.setId(UUID.randomUUID().toString());
        }
        if (entity.getCreatedAt() == null) {
            entity.setCreatedAt(LocalDateTime.now());
        }
        VoiceSupportSession session = entity.getSession() != null && entity.getSession().getId() != null
                ? sessions.findById(entity.getSession().getId()).orElse(entity.getSession())
                : null;
        if (session != null) {
            List<MessageRecord> list = new ArrayList<>(readRecords(session));
            list.removeIf(r -> entity.getId().equals(r.id()));
            list.add(toRecord(entity));
            session.setMessagesJson(JsonPayloadCodec.toJson(list));
            sessions.save(session);
        }
        return entity;
    }

    private List<MessageRecord> readRecords(VoiceSupportSession session) {
        String json = session.getMessagesJson();
        if (json == null || json.isBlank()) return List.of();
        try {
            List<MessageRecord> list = JsonPayloadCodec.mapper().readValue(json, LIST_TYPE);
            return list == null ? List.of() : list;
        } catch (Exception ex) {
            return List.of();
        }
    }

    private static MessageRecord toRecord(VoiceSupportMessage m) {
        return new MessageRecord(
                m.getId(), m.getSenderRole(), m.getSenderName(), m.getMessageText(),
                m.getAudioDurationSec(), m.getAudioStoragePath(), m.getAudioMimeType(),
                m.getAudioSizeBytes(), m.getCreatedAt());
    }

    private static VoiceSupportMessage toEntity(MessageRecord r, VoiceSupportSession session) {
        VoiceSupportMessage m = new VoiceSupportMessage();
        m.setId(r.id());
        m.setSession(session);
        m.setSenderRole(r.senderRole());
        m.setSenderName(r.senderName());
        m.setMessageText(r.messageText());
        m.setAudioDurationSec(r.audioDurationSec());
        m.setAudioStoragePath(r.audioStoragePath());
        m.setAudioMimeType(r.audioMimeType());
        m.setAudioSizeBytes(r.audioSizeBytes());
        m.setCreatedAt(r.createdAt());
        return m;
    }
}
