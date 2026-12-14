package com.carenest.backend.repository;

import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.enums.ServiceRequestStatus;
import java.util.Collection;
import java.util.Optional;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ServiceRequestRepository extends JpaRepository<ServiceRequest, String> {
    @Query("""
            select sr from ServiceRequest sr
            where sr.familyMember.id = :familyMemberId
              and exists (
                select g from ElderGuardian g
                where g.elder = sr.elder and g.familyMember.id = :ownerId
              )
            """)
    Page<ServiceRequest> findByGuardianRequestAndElder(
            @Param("familyMemberId") String familyMemberId,
            @Param("ownerId") String ownerId,
            Pageable page);
    Page<ServiceRequest> findByElder_Id(String elderId, Pageable page);
    Page<ServiceRequest> findByManager_IdAndElder_ManagedByManager_Id(String id, String managerId, Pageable page);
    Page<ServiceRequest> findByCaregiver_IdAndStatusIn(String id, Collection<ServiceRequestStatus> statuses, Pageable page);
    Optional<ServiceRequest> findFirstByElder_IdAndStatusOrderByCreatedAtDesc(String elderId, ServiceRequestStatus status);
    List<ServiceRequest> findByManager_Id(String managerId);
}
