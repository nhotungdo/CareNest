package com.carenest.backend.repository;

import com.carenest.backend.entity.Device;
import com.carenest.backend.enums.DeviceType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeviceRepository extends JpaRepository<Device, Long> {
    Page<Device> findByUser_Id(Long userId, Pageable pageable);
    Page<Device> findByUser_IdAndDeviceType(Long userId, DeviceType deviceType, Pageable pageable);
}
