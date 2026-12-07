package com.carenest.backend.repository;

import com.carenest.backend.entity.Notification;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    Page<Notification> findByUser_Id(Long userId, Pageable pageable);
    Page<Notification> findByUser_IdAndIsRead(Long userId, boolean read, Pageable pageable);
    Optional<Notification> findByIdAndUser_Id(Long id, Long userId);
}
