package com.carenest.backend.module.companion.repository;

import com.carenest.backend.module.companion.entity.AiCompanionSetting;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface AiCompanionSettingRepository extends JpaRepository<AiCompanionSetting, String> {
    Optional<AiCompanionSetting> findByElderId(String elderId);
}
