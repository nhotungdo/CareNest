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

    @Query(
            value = """
                    SELECT s.* FROM monitoring_shifts s
                    WHERE s.shift_status IN :statuses
                      AND s.elder_ids_json IS NOT NULL
                      AND JSON_CONTAINS(s.elder_ids_json, JSON_QUOTE(:elderId))
                    ORDER BY CASE WHEN s.shift_status = 'ACTIVE' THEN 0 ELSE 1 END,
                             s.shift_date DESC
                    """,
            nativeQuery = true)
    List<MonitoringShift> findCoveringElderNative(
            @Param("elderId") String elderId,
            @Param("statuses") Collection<String> statuses);

    default List<MonitoringShift> findCoveringElder(
            String elderId,
            Collection<ShiftStatus> statuses) {
        return findCoveringElderNative(elderId, statuses.stream().map(Enum::name).toList());
    }
}
