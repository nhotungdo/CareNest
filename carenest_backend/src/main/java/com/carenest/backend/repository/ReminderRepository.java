package com.carenest.backend.repository;

import com.carenest.backend.entity.Reminder;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReminderRepository extends JpaRepository<Reminder, String> {
    Page<Reminder> findByElder_Id(String id, Pageable page);

    Page<Reminder> findByElder_IdOrderByRemindTimeAsc(String elderId, Pageable page);

    List<Reminder> findByElder_IdAndIsActiveTrueOrderByRemindTimeAsc(String elderId);

    List<Reminder> findByIsActiveTrue();

    boolean existsByElder_IdAndRemindTimeAndReminderTitleIgnoreCaseAndIsActiveTrue(
            String elderId, String remindTime, String reminderTitle);

    boolean existsByElder_IdAndRemindTimeAndReminderTitleIgnoreCaseAndIsActiveTrueAndIdNot(
            String elderId, String remindTime, String reminderTitle, String excludeId);
}
