package com.carenest.backend.repository;

import com.carenest.backend.entity.Camera;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CameraRepository extends JpaRepository<Camera, String> {
    Page<Camera> findByElder_Id(String id, Pageable page);

    java.util.Optional<Camera> findFirstByElder_Id(String id);

    boolean existsBySerialNumber(String serialNumber);
}
