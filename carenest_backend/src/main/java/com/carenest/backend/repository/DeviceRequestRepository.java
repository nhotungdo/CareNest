package com.carenest.backend.repository;

import com.carenest.backend.entity.DeviceRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeviceRequestRepository extends JpaRepository<DeviceRequest, String> {
    Page<DeviceRequest> findAllByOrderByCreatedAtDesc(Pageable page);

    Page<DeviceRequest> findByFamilyMember_IdOrderByCreatedAtDesc(String familyMemberId, Pageable page);
}
