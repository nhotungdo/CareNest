package com.carenest.backend.repository;

import com.carenest.backend.entity.ElderMedicalRecord;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ElderMedicalRecordRepository extends JpaRepository<ElderMedicalRecord, String> {
    List<ElderMedicalRecord> findByElder_IdOrderByCreatedAtDesc(String elderId);
    Optional<ElderMedicalRecord> findByIdAndElder_Id(String id, String elderId);
}
