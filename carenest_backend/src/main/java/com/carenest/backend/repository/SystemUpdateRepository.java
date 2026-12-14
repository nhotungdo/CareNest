package com.carenest.backend.repository;

import com.carenest.backend.entity.SystemUpdate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SystemUpdateRepository extends JpaRepository<SystemUpdate, String> {
    List<SystemUpdate> findAllByOrderByCreatedAtDesc();
}
