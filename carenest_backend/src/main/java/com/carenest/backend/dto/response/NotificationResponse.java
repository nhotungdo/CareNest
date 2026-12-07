package com.carenest.backend.dto.response;

import com.carenest.backend.enums.NotificationType;
import java.time.LocalDateTime;

public record NotificationResponse(
        Long id,
        String title,
        String body,
        NotificationType notificationType,
        Long referenceId,
        Boolean isRead,
        LocalDateTime createdAt) {}
