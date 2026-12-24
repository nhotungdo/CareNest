package com.carenest.backend.repository;

import com.carenest.backend.entity.VoiceSupportSession;
import com.carenest.backend.enums.VoiceSupportStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VoiceSupportSessionRepository extends JpaRepository<VoiceSupportSession, String> {
    List<VoiceSupportSession> findAllByOrderByRequestedAtDesc();

    List<VoiceSupportSession> findTop200ByOrderByRequestedAtDesc();

    List<VoiceSupportSession> findBySessionStatusOrderByRequestedAtDesc(VoiceSupportStatus status);

    List<VoiceSupportSession> findTop200BySessionStatusOrderByRequestedAtDesc(VoiceSupportStatus status);

    List<VoiceSupportSession> findByElder_IdOrderByRequestedAtDesc(String elderId);

    List<VoiceSupportSession> findByElder_IdAndSessionStatusOrderByRequestedAtDesc(
            String elderId, VoiceSupportStatus status);

    Optional<VoiceSupportSession> findFirstByElder_IdAndSessionStatusInOrderByRequestedAtDesc(
            String elderId, Collection<VoiceSupportStatus> statuses);
}
