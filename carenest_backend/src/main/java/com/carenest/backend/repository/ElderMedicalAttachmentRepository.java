package com.carenest.backend.repository;

import com.carenest.backend.entity.ElderMedicalAttachment;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ElderMedicalAttachmentRepository extends JpaRepository<ElderMedicalAttachment, String> {
    List<ElderMedicalAttachment> findByElder_IdOrderByUploadedAtDesc(String elderId);
    Optional<ElderMedicalAttachment> findByIdAndElder_Id(String id, String elderId);
}
