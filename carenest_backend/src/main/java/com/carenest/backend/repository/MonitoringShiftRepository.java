package com.carenest.backend.repository;

import com.carenest.backend.entity.MonitoringShift;
import com.carenest.backend.enums.ShiftStatus;
import com.carenest.backend.enums.WorkShift;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MonitoringShiftRepository extends JpaRepository<MonitoringShift, String> {
    List<MonitoringShift> findByShiftDateAndShiftStatusNot(LocalDate shiftDate, ShiftStatus excludedStatus);
    List<MonitoringShift> findByStaff_IdAndShiftStatusIn(String staffId, Collection<ShiftStatus> statuses);
    Page<MonitoringShift> findByShiftDate(LocalDate shiftDate, Pageable page);
    Page<MonitoringShift> findByShiftDateAndWorkShift(LocalDate shiftDate, WorkShift workShift, Pageable page);
    Page<MonitoringShift> findByStaff_Id(String staffId, Pageable page);
    List<MonitoringShift> findByStaff_Id(String staffId);

    @Query("""
            SELECT DISTINCT s FROM MonitoringShift s
            JOIN s.shiftElders se
            WHERE se.elder.id = :elderId
              AND s.shiftStatus IN :statuses
            ORDER BY CASE WHEN s.shiftStatus = com.carenest.backend.enums.ShiftStatus.ACTIVE THEN 0 ELSE 1 END,
                     s.shiftDate DESC
            """)
    List<MonitoringShift> findCoveringElder(
            @Param("elderId") String elderId,
            @Param("statuses") Collection<ShiftStatus> statuses);
}
