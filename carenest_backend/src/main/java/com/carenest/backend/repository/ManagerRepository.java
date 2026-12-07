package com.carenest.backend.repository;

import com.carenest.backend.entity.Manager;
import com.carenest.backend.enums.AccountStatus;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ManagerRepository extends JpaRepository<Manager, String> {
    Optional<Manager> findByEmail(String email);
    Optional<Manager> findByIdAndAccountStatus(String id, AccountStatus status);
}
