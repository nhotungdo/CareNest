package com.carenest.backend.repository;

import com.carenest.backend.entity.Smartwatch;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SmartwatchRepository extends JpaRepository<Smartwatch, String> {
    Optional<Smartwatch> findByElder_Id(String id);

    Page<Smartwatch> findByElder_Id(String id, Pageable page);

    boolean existsByElder_Id(String elderId);

    boolean existsBySerialNumber(String serialNumber);

    boolean existsBySerialNumberIgnoreCase(String serialNumber);

    Optional<Smartwatch> findFirstBySerialNumberIgnoreCase(String serialNumber);
}
