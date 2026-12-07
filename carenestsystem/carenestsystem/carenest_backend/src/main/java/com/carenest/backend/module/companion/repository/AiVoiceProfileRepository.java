package com.carenest.backend.module.companion.repository;

import com.carenest.backend.module.companion.entity.AiVoiceProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AiVoiceProfileRepository extends JpaRepository<AiVoiceProfile, String> {
    List<AiVoiceProfile> findByIsActiveTrue();
}
