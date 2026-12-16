package com.carenest.backend.repository;

import com.carenest.backend.entity.SystemConfig;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SystemConfigRepository extends JpaRepository<SystemConfig, String> {
    List<SystemConfig> findByConfigGroupOrderByCreatedAtAsc(String configGroup);
    List<SystemConfig> findByConfigGroupAndIsActiveTrueOrderByCreatedAtAsc(String configGroup);
    Optional<SystemConfig> findByConfigGroupAndConfigKey(String configGroup, String configKey);
    boolean existsByConfigGroupAndConfigKey(String configGroup, String configKey);
    void deleteByConfigGroupAndConfigKey(String configGroup, String configKey);
}
