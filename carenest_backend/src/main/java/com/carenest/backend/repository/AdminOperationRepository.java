package com.carenest.backend.repository;

import com.carenest.backend.entity.AdminOperation;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminOperationRepository extends JpaRepository<AdminOperation, String> {
    Page<AdminOperation> findByRecordTypeOrderByCreatedAtDesc(String recordType, Pageable pageable);
    List<AdminOperation> findByRecordTypeOrderByCreatedAtDesc(String recordType);
    List<AdminOperation> findByRecordTypeAndStatusOrderByCreatedAtDesc(String recordType, String status);
    Optional<AdminOperation> findByIdAndRecordType(String id, String recordType);
    long countByRecordType(String recordType);
}
