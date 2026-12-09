package com.carenest.backend.repository;

import com.carenest.backend.entity.Staff;
import com.carenest.backend.enums.AccountStatus;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StaffRepository extends JpaRepository<Staff, String> {
    Optional<Staff> findByEmail(String email);
    Optional<Staff> findByPhone(String phone);
    Optional<Staff> findByIdAndAccountStatus(String id, AccountStatus status);
    boolean existsByEmail(String email);
    boolean existsByPhone(String phone);
    boolean existsByEmailAndIdNot(String email, String id);
    boolean existsByPhoneAndIdNot(String phone, String id);
}
