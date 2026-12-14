package com.carenest.backend.repository;

import com.carenest.backend.entity.CaregiverDoc;
import com.carenest.backend.enums.CaregiverDocType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CaregiverDocRepository extends JpaRepository<CaregiverDoc, String> {
    Optional<CaregiverDoc> findFirstByCaregiver_IdAndDocTypeOrderByUploadedAtDesc(
            String id, CaregiverDocType type);

    Optional<CaregiverDoc> findFirstByCaregiver_IdAndDocTypeAndFileContentIsNotNullOrderByUploadedAtDesc(
            String id, CaregiverDocType type);

    @Query("""
            select distinct d.docType from CaregiverDoc d
            where d.caregiver.id = :id
              and (d.fileContent is not null or d.fileUrl like 'gcs://%')
            """)
    List<CaregiverDocType> uploadedTypes(@Param("id") String id);
    Page<CaregiverDoc> findByCaregiver_Id(String id, Pageable page);
}
