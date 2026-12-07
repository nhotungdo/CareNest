package com.carenest.backend.repository;

import com.carenest.backend.entity.MedicationSchedule;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MedicationScheduleRepository extends JpaRepository<MedicationSchedule, Long> {
    Page<MedicationSchedule> findByUser_Id(Long userId, Pageable pageable);
}
