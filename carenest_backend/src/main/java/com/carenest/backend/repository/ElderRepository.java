package com.carenest.backend.repository;

import com.carenest.backend.entity.Elder;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ElderRepository extends JpaRepository<Elder, String> {
    @Query("""
            select distinct g.elder from ElderGuardian g
            where g.familyMember.id = :familyMemberId
            order by g.elder.createdAt desc
            """)
    Page<Elder> findByGuardianId(@Param("familyMemberId") String familyMemberId, Pageable page);

    @Query("""
            select distinct g.elder from ElderGuardian g
            where g.familyMember.id = :familyMemberId
            """)
    List<Elder> findAllByGuardianId(@Param("familyMemberId") String familyMemberId);

    Page<Elder> findByAssignedStaff_Id(String id, Pageable page);
    List<Elder> findByAssignedStaff_Id(String id);
    Page<Elder> findByManagedByManager_Id(String id, Pageable page);
    List<Elder> findByManagedByManager_Id(String id);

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
