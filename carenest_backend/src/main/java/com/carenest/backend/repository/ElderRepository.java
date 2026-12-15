package com.carenest.backend.repository;

import com.carenest.backend.entity.Elder;
import com.carenest.backend.enums.AccountStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ElderRepository extends JpaRepository<Elder, String> {
    Optional<Elder> findByPhone(String phone);
    List<Elder> findByDateOfBirth(LocalDate dateOfBirth);
    Optional<Elder> findByIdAndAccountStatus(String id, AccountStatus status);
    boolean existsByPhone(String phone);

    @Query("""
            select e from Elder e
            where exists (
                select 1 from ElderGuardian g
                where g.elder = e and g.familyMember.id = :familyMemberId
            )
            """)
    Page<Elder> findByGuardianId(@Param("familyMemberId") String familyMemberId, Pageable page);

    @Query("""
            select e from Elder e
            where exists (
                select 1 from ElderGuardian g
                where g.elder = e and g.familyMember.id = :familyMemberId
            )
            order by e.createdAt desc
            """)
    List<Elder> findAllByGuardianId(@Param("familyMemberId") String familyMemberId);
    Page<Elder> findByAssignedStaff_Id(String id, Pageable page);
    List<Elder> findByAssignedStaff_Id(String id);
    Page<Elder> findByManagedByManager_Id(String id, Pageable page);
    List<Elder> findByManagedByManager_Id(String id);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select g.elder from ElderGuardian g
            where g.elder.id = :elderId and g.familyMember.id = :familyMemberId
            """)
    Optional<Elder> findByIdAndFamilyMember_Id(
            @Param("elderId") String elderId,
            @Param("familyMemberId") String familyMemberId);

    @Query("""
            select (count(g) > 0) from ElderGuardian g
            where g.elder.id = :elderId and g.familyMember.id = :familyMemberId
            """)
    boolean existsByIdAndGuardianId(
            @Param("elderId") String elderId,
            @Param("familyMemberId") String familyMemberId);
    boolean existsByIdAndAssignedStaff_Id(String elderId, String staffId);
    boolean existsByIdAndManagedByManager_Id(String elderId, String managerId);
}
