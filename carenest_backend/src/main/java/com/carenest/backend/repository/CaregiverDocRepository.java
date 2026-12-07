package com.carenest.backend.repository;

import com.carenest.backend.entity.CaregiverDoc;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CaregiverDocRepository extends JpaRepository<CaregiverDoc, String> {
    Page<CaregiverDoc> findByCaregiver_Id(String id, Pageable page);
}
