package com.carenest.backend.repository;

import com.carenest.backend.entity.Manager;
import com.carenest.backend.enums.AccountStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ManagerRepository extends JpaRepository<Manager, String> {
    List<Manager> findByPhone(String phone);
    Optional<Manager> findByIdAndAccountStatus(String id, AccountStatus status);
}
