package com.carenest.backend.repository;

import com.carenest.backend.entity.MonitoringShiftElder;
import com.carenest.backend.enums.ShiftStatus;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MonitoringShiftElderRepository extends JpaRepository<MonitoringShiftElder, String> {
    List<MonitoringShiftElder> findByShift_Staff_IdAndShift_ShiftStatusIn(
            String staffId, Collection<ShiftStatus> statuses);
    boolean existsByShift_Staff_IdAndElder_IdAndShift_ShiftStatusIn(
            String staffId, String elderId, Collection<ShiftStatus> statuses);
}
