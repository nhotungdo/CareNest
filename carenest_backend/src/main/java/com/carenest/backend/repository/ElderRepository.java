package com.carenest.backend.repository;

import com.carenest.backend.entity.Elder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ElderRepository extends JpaRepository<Elder, String> {
    Page<Elder> findByFamilyMember_Id(String id, Pageable page);
    Page<Elder> findByAssignedStaff_Id(String id, Pageable page);
    Page<Elder> findByManagedByManager_Id(String id, Pageable page);
    boolean existsByIdAndFamilyMember_Id(String elderId, String familyMemberId);
    boolean existsByIdAndAssignedStaff_Id(String elderId, String staffId);
    boolean existsByIdAndManagedByManager_Id(String elderId, String managerId);
}
