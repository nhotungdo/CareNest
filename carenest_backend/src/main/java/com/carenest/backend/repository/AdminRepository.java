package com.carenest.backend.repository;

import com.carenest.backend.entity.Admin;
import com.carenest.backend.enums.AdminStatus;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminRepository extends JpaRepository<Admin, String> {
    Optional<Admin> findByPhone(String phone);
    Optional<Admin> findByUsername(String username);
    Optional<Admin> findByIdAndStatus(String id, AdminStatus status);
    boolean existsByPhone(String phone);
    boolean existsByPhoneAndIdNot(String phone, String id);
    boolean existsByUsername(String username);
}
