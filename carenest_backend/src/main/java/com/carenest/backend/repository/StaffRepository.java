package com.carenest.backend.repository;

import com.carenest.backend.entity.Staff;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.WorkShift;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StaffRepository extends JpaRepository<Staff, String> {
    Optional<Staff> findByEmail(String email);
    Optional<Staff> findByIdAndAccountStatus(String id, AccountStatus status);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCaseAndIdNot(String email, String id);
    boolean existsByPhone(String phone);
    boolean existsByPhoneAndIdNot(String phone, String id);
    Page<Staff> findByWorkShift(WorkShift workShift, Pageable page);
    Page<Staff> findByIsOnlineOnDuty(Boolean isOnlineOnDuty, Pageable page);
    Page<Staff> findByWorkShiftAndIsOnlineOnDuty(WorkShift workShift, Boolean isOnlineOnDuty, Pageable page);
    List<Staff> findByIsOnlineOnDutyTrueAndAccountStatus(AccountStatus accountStatus);
}
