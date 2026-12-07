package com.carenest.backend.repository;

import com.carenest.backend.entity.Admin;
import com.carenest.backend.enums.AdminStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminRepository extends JpaRepository<Admin, String> {
    List<Admin> findByUsernameOrEmail(String username, String email);
    Optional<Admin> findByIdAndStatus(String id, AdminStatus status);
}
