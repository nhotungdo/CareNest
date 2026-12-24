package com.carenest.backend.repository;

import com.carenest.backend.entity.StaffAttendanceLog;
import com.carenest.backend.enums.AttendanceStatus;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StaffAttendanceLogRepository extends JpaRepository<StaffAttendanceLog, String> {
    Optional<StaffAttendanceLog> findFirstByStaff_IdAndAttendanceStatusOrderByCheckInAtDesc(
            String staffId, AttendanceStatus status);

    Optional<StaffAttendanceLog> findFirstByStaff_IdAndShift_IdOrderByCheckInAtAsc(
            String staffId, String shiftId);

    Optional<StaffAttendanceLog> findFirstByStaff_IdOrderByCheckInAtDesc(String staffId);

    @Query("select a from StaffAttendanceLog a where a.staff.id in :staffIds order by a.checkInAt desc")
    List<StaffAttendanceLog> findByStaffIdInOrderByCheckInAtDesc(@Param("staffIds") Collection<String> staffIds);

    List<StaffAttendanceLog> findByStaff_IdAndWorkDateOrderByCheckInAtDesc(String staffId, LocalDate workDate);

    @Query(
            value = """
                    SELECT a FROM StaffAttendanceLog a
                    JOIN FETCH a.staff s
                    LEFT JOIN FETCH a.shift sh
                    WHERE (:workDate IS NULL OR a.workDate = :workDate)
                      AND (:fromDate IS NULL OR a.workDate >= :fromDate)
                      AND (:toDate IS NULL OR a.workDate <= :toDate)
                      AND (:staffId IS NULL OR s.id = :staffId)
                      AND (:status IS NULL OR a.attendanceStatus = :status)
                    ORDER BY a.checkInAt DESC
                    """,
            countQuery = """
                    SELECT COUNT(a) FROM StaffAttendanceLog a
                    WHERE (:workDate IS NULL OR a.workDate = :workDate)
                      AND (:fromDate IS NULL OR a.workDate >= :fromDate)
                      AND (:toDate IS NULL OR a.workDate <= :toDate)
                      AND (:staffId IS NULL OR a.staff.id = :staffId)
                      AND (:status IS NULL OR a.attendanceStatus = :status)
                    """)
    Page<StaffAttendanceLog> searchLogs(
            @Param("workDate") LocalDate workDate,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("staffId") String staffId,
            @Param("status") AttendanceStatus status,
            Pageable pageable);
}
