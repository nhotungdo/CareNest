package com.carenest.backend.repository;

import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.enums.AccountStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FamilyMemberRepository extends JpaRepository<FamilyMember, String> {
    List<FamilyMember> findByPhoneOrEmail(String phone, String email);
    Optional<FamilyMember> findByIdAndAccountStatus(String id, AccountStatus status);
}
