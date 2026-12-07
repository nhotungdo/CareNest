package com.carenest.backend.repository;

import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.RecruitmentStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CaregiverRepository extends JpaRepository<Caregiver, String> {
    List<Caregiver> findByPhoneOrEmail(String phone, String email);
    Optional<Caregiver> findByIdAndAccountStatus(String id, AccountStatus status);
    Page<Caregiver> findByRecruitmentStatus(RecruitmentStatus status, Pageable page);
}
