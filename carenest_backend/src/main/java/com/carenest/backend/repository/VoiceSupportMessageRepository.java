package com.carenest.backend.repository;

import com.carenest.backend.entity.VoiceSupportMessage;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VoiceSupportMessageRepository extends JpaRepository<VoiceSupportMessage, String> {
    List<VoiceSupportMessage> findBySession_IdOrderByCreatedAtAsc(String sessionId);
}
