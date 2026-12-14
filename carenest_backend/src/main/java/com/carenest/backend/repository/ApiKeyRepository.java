package com.carenest.backend.repository;

import com.carenest.backend.entity.ApiKey;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApiKeyRepository extends JpaRepository<ApiKey, String> {
    List<ApiKey> findAllByOrderByCreatedAtDesc();
}
