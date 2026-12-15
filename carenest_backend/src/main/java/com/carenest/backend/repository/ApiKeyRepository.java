package com.carenest.backend.repository;

import com.carenest.backend.entity.ApiKey;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApiKeyRepository extends JpaRepository<ApiKey, String> {
    List<ApiKey> findAllByOrderByCreatedAtDesc();

    Optional<ApiKey> findFirstByProviderAndStatusOrderByCreatedAtDesc(String provider, String status);

    List<ApiKey> findByProviderAndStatusOrderByCreatedAtDesc(String provider, String status);

    boolean existsByProvider(String provider);
}
