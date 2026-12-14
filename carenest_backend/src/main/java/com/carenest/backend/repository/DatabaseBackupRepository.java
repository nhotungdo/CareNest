package com.carenest.backend.repository;

import com.carenest.backend.entity.DatabaseBackup;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DatabaseBackupRepository extends JpaRepository<DatabaseBackup, String> {
    List<DatabaseBackup> findAllByOrderByCreatedAtDesc();
}
