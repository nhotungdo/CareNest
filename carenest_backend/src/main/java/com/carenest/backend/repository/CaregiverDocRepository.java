package com.carenest.backend.repository;

import com.carenest.backend.entity.CaregiverDoc;
import com.carenest.backend.enums.CaregiverDocType;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CaregiverDocRepository extends JpaRepository<CaregiverDoc, String> {
    @Query("""
            select d from CaregiverDoc d
            where d.caregiver.id = :id and d.docType = :type
              and (d.storageObjectKey is not null or d.fileContent is not null)
            order by d.uploadedAt desc, d.id desc
            """)
    List<CaregiverDoc> findUploaded(@Param("id") String id, @Param("type") CaregiverDocType type, Pageable page);

    @Query("""
            select distinct d.docType from CaregiverDoc d
            where d.caregiver.id = :id and (d.storageObjectKey is not null or d.fileContent is not null)
            """)
    List<CaregiverDocType> uploadedTypes(@Param("id") String id);
    Page<CaregiverDoc> findByCaregiver_Id(String id, Pageable page);
}
