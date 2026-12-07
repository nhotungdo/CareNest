package com.carenest.backend.repository;

import com.carenest.backend.entity.Staff;
import com.carenest.backend.enums.AccountStatus;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StaffRepository extends JpaRepository<Staff, String> {
    Optional<Staff> findByEmail(String email);
    Optional<Staff> findByIdAndAccountStatus(String id, AccountStatus status);
}
