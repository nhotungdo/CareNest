package com.carenest.backend.repository;

import com.carenest.backend.entity.Smartwatch;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SmartwatchRepository extends JpaRepository<Smartwatch, String> {
    Optional<Smartwatch> findByElder_Id(String id);
}
