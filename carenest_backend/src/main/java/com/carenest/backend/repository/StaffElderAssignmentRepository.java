package com.carenest.backend.repository;

import com.carenest.backend.entity.StaffElderAssignment;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StaffElderAssignmentRepository extends JpaRepository<StaffElderAssignment, String> {
    @Query("select a from StaffElderAssignment a join fetch a.elder where a.staff.id = :staffId order by a.assignedAt desc")
    List<StaffElderAssignment> findByStaffIdWithElder(@Param("staffId") String staffId);

    @Query("select a.elder.id from StaffElderAssignment a where a.staff.id = :staffId")
    List<String> findElderIdsByStaffId(@Param("staffId") String staffId);

    @Query("select a.staff.id, a.elder.id from StaffElderAssignment a where a.staff.id in :staffIds")
    List<Object[]> findStaffAndElderIdsByStaffIds(@Param("staffIds") Collection<String> staffIds);

    boolean existsByStaff_IdAndElder_Id(String staffId, String elderId);

    @Modifying
    @Query("delete from StaffElderAssignment a where a.staff.id = :staffId")
    void deleteByStaffId(@Param("staffId") String staffId);
}
