package com.carenest.backend.repository;

import com.carenest.backend.entity.ServerMaintenance;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ServerMaintenanceRepository extends JpaRepository<ServerMaintenance, String> {
    Page<ServerMaintenance> findByAdmin_Id(String id, Pageable page);
    Page<ServerMaintenance> findAllByOrderByPerformedAtDesc(Pageable page);
}
