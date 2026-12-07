package com.carenest.backend.module.reminder.repository;

import com.carenest.backend.module.reminder.entity.Reminder;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ReminderRepository extends JpaRepository<Reminder, String> {
    List<Reminder> findByElderIdAndIsActiveTrueOrderByRemindTimeAsc(String elderId);
}
