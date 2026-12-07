package com.carenest.backend.repository;

import com.carenest.backend.entity.ProblemSolving;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProblemSolvingRepository extends JpaRepository<ProblemSolving, String> {
    Page<ProblemSolving> findByAlert_IdAndStaff_Id(String alertId, String staffId, Pageable page);
}
