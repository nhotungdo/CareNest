package com.carenest.backend.repository;

import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.RecruitmentStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CaregiverRepository extends JpaRepository<Caregiver, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Caregiver c where c.id = :id")
    Optional<Caregiver> findForUpdate(@Param("id") String id);

    Page<Caregiver> findByRecruitmentStatusAndSubmittedAtIsNotNull(RecruitmentStatus status, Pageable page);
    Optional<Caregiver> findByPhone(String phone);
    Optional<Caregiver> findByIdAndAccountStatus(String id, AccountStatus status);
    Page<Caregiver> findByRecruitmentStatus(RecruitmentStatus status, Pageable page);
    boolean existsByPhone(String phone);
    boolean existsByPhoneAndIdNot(String phone, String id);
    List<Caregiver> findByApprovedByManager_Id(String managerId);
}
