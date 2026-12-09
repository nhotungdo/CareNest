package com.carenest.backend.repository;

import com.carenest.backend.entity.AiVoiceProfile;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiVoiceProfileRepository extends JpaRepository<AiVoiceProfile, String> {
    List<AiVoiceProfile> findByIsActiveTrue();
}
