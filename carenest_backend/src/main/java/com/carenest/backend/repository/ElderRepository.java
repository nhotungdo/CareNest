package com.carenest.backend.repository;

import com.carenest.backend.entity.Elder;
import com.carenest.backend.enums.AccountStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ElderRepository extends JpaRepository<Elder, String> {
    Optional<Elder> findByPhone(String phone);
    Optional<Elder> findByIdAndAccountStatus(String id, AccountStatus status);
    boolean existsByPhone(String phone);
    boolean existsByPhoneAndIdNot(String phone, String id);
    Page<Elder> findByFamilyMember_Id(String id, Pageable page);
    Page<Elder> findByAssignedStaff_Id(String id, Pageable page);
    List<Elder> findByAssignedStaff_Id(String id);
    Page<Elder> findByManagedByManager_Id(String id, Pageable page);
    List<Elder> findByManagedByManager_Id(String id);
    boolean existsByIdAndFamilyMember_Id(String elderId, String familyMemberId);
    boolean existsByIdAndAssignedStaff_Id(String elderId, String staffId);
    boolean existsByIdAndManagedByManager_Id(String elderId, String managerId);
}
