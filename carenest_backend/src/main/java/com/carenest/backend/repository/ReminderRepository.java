package com.carenest.backend.repository;

import com.carenest.backend.entity.Reminder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReminderRepository extends JpaRepository<Reminder, String> {
    Page<Reminder> findByElder_Id(String id, Pageable page);
}
