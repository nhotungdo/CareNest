package com.carenest.backend.repository;

import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.enums.AccountStatus;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FamilyMemberRepository extends JpaRepository<FamilyMember, String> {
    Optional<FamilyMember> findByPhone(String phone);
    Optional<FamilyMember> findByIdAndAccountStatus(String id, AccountStatus status);
    boolean existsByPhone(String phone);
    boolean existsByPhoneAndIdNot(String phone, String id);
}
