package com.carenest.backend.repository;

import com.carenest.backend.entity.AuthTokenRevocation;
import com.carenest.backend.entity.AuthTokenRevocationId;
import com.carenest.backend.enums.UserRole;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuthTokenRevocationRepository
        extends JpaRepository<AuthTokenRevocation, AuthTokenRevocationId> {
    Optional<AuthTokenRevocation> findByAccountIdAndAccountRole(String accountId, UserRole accountRole);
}
