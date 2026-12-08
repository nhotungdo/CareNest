package com.carenest.backend.repository;

import com.carenest.backend.entity.AiCompanionSetting;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiCompanionSettingRepository extends JpaRepository<AiCompanionSetting, String> {
    Optional<AiCompanionSetting> findByElderId(String elderId);
}
