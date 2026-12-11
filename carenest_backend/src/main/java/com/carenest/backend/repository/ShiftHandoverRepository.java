package com.carenest.backend.repository;

import com.carenest.backend.entity.ShiftHandover;
import com.carenest.backend.enums.WorkShift;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShiftHandoverRepository extends JpaRepository<ShiftHandover, String> {
    List<ShiftHandover> findByShiftDateOrderByCreatedAtDesc(LocalDate shiftDate);
    List<ShiftHandover> findByShiftDateAndWorkShiftOrderByCreatedAtDesc(LocalDate shiftDate, WorkShift workShift);
    List<ShiftHandover> findTop20ByOrderByCreatedAtDesc();
    boolean existsByHandedOverByStaff_Id(String staffId);
    List<ShiftHandover> findByReceivedByStaff_Id(String staffId);
}
