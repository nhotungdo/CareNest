package com.carenest.backend.repository;

import com.carenest.backend.entity.CareService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CareServiceRepository extends JpaRepository<CareService, Long> {
    Page<CareService> findByIsActiveTrue(Pageable pageable);
}
