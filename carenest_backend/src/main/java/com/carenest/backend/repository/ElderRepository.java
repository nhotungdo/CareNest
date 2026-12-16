package com.carenest.backend.repository;

import com.carenest.backend.entity.Elder;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.ShiftStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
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
    List<Elder> findAllByLocalEmergencyPhoneOrderByCreatedAtDesc(String localEmergencyPhone);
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

    @Query(
            value = """
                    select e.* from elders e
                    where e.assigned_staff_id = :staffId
                       or exists (
                           select 1 from staffs s
                           where s.id = :staffId
                             and s.assigned_elder_ids_json is not null
                             and json_contains(s.assigned_elder_ids_json, json_quote(e.id))
                       )
                       or exists (
                           select 1 from monitoring_shifts ms
                           where ms.staff_id = :staffId
                             and ms.shift_status in :openStatuses
                             and ms.elder_ids_json is not null
                             and json_contains(ms.elder_ids_json, json_quote(e.id))
                       )
                    """,
            countQuery = """
                    select count(*) from elders e
                    where e.assigned_staff_id = :staffId
                       or exists (
                           select 1 from staffs s
                           where s.id = :staffId
                             and s.assigned_elder_ids_json is not null
                             and json_contains(s.assigned_elder_ids_json, json_quote(e.id))
                       )
                       or exists (
                           select 1 from monitoring_shifts ms
                           where ms.staff_id = :staffId
                             and ms.shift_status in :openStatuses
                             and ms.elder_ids_json is not null
                             and json_contains(ms.elder_ids_json, json_quote(e.id))
                       )
                    """,
            nativeQuery = true)
    Page<Elder> findAccessibleByStaffNative(
            @Param("staffId") String staffId,
            @Param("openStatuses") Collection<String> openStatuses,
            Pageable page);

    default Page<Elder> findAccessibleByStaff(
            String staffId,
            Collection<ShiftStatus> openStatuses,
            Pageable page) {
        return findAccessibleByStaffNative(
                staffId,
                openStatuses.stream().map(Enum::name).toList(),
                page);
    }

    @Query(
            value = """
                    select count(*) from elders e
                    where e.id = :elderId
                      and (
                          e.assigned_staff_id = :staffId
                          or exists (
                              select 1 from staffs s
                              where s.id = :staffId
                                and s.assigned_elder_ids_json is not null
                                and json_contains(s.assigned_elder_ids_json, json_quote(e.id))
                          )
                          or exists (
                              select 1 from monitoring_shifts ms
                              where ms.staff_id = :staffId
                                and ms.shift_status in :openStatuses
                                and ms.elder_ids_json is not null
                                and json_contains(ms.elder_ids_json, json_quote(e.id))
                          )
                      )
                    """,
            nativeQuery = true)
    long countAccessibleByStaffNative(
            @Param("elderId") String elderId,
            @Param("staffId") String staffId,
            @Param("openStatuses") Collection<String> openStatuses);

    default boolean existsAccessibleByStaff(
            String elderId,
            String staffId,
            Collection<ShiftStatus> openStatuses) {
        return countAccessibleByStaffNative(
                elderId,
                staffId,
                openStatuses.stream().map(Enum::name).toList()) > 0;
    }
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
