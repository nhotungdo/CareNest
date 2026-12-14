package com.carenest.backend.repository;

import com.carenest.backend.entity.ElderGuardian;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ElderGuardianRepository extends JpaRepository<ElderGuardian, String> {
    boolean existsByElder_IdAndFamilyMember_Id(String elderId, String familyMemberId);

    List<ElderGuardian> findByElder_IdOrderByIsPrimaryDescCreatedAtAsc(String elderId);

    List<ElderGuardian> findByFamilyMember_Id(String familyMemberId);

    Optional<ElderGuardian> findByElder_IdAndFamilyMember_Id(String elderId, String familyMemberId);

    Optional<ElderGuardian> findFirstByElder_IdOrderByIsPrimaryDescCreatedAtAsc(String elderId);
}
