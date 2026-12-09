package com.carenest.backend.repository;

import com.carenest.backend.entity.Admin;
import com.carenest.backend.enums.AdminStatus;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminRepository extends JpaRepository<Admin, String> {
    Optional<Admin> findByEmail(String email);
    Optional<Admin> findByPhone(String phone);
    Optional<Admin> findByIdAndStatus(String id, AdminStatus status);
    boolean existsByEmail(String email);
    boolean existsByPhone(String phone);
    boolean existsByEmailAndIdNot(String email, String id);
    boolean existsByPhoneAndIdNot(String phone, String id);
}
