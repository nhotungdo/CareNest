package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.NotificationResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.Notification;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.NotificationRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NotificationServiceImpl implements NotificationService {
    private final NotificationRepository repository;

    @Override
    public PageResponse<NotificationResponse> list(CustomUserDetails actor, Boolean read, int page, int size) {
        var pageable = ApiPage.of(page, size);
        var notifications = read == null ? repository.findByUser_Id(actor.id(), pageable)
                : repository.findByUser_IdAndIsRead(actor.id(), read, pageable);
        return PageResponse.from(notifications.map(this::toResponse));
    }

    @Override
    @Transactional
    public NotificationResponse markRead(CustomUserDetails actor, Long id) {
        var notification = repository.findByIdAndUser_Id(id, actor.id())
                .orElseThrow(ResourceNotFoundException::new);
        notification.setIsRead(true);
        return toResponse(notification);
    }

    private NotificationResponse toResponse(Notification entity) {
        return new NotificationResponse(
                entity.getId(),
                entity.getTitle(),
                entity.getBody(),
                entity.getNotificationType(),
                entity.getReferenceId(),
                entity.getIsRead(),
                entity.getCreatedAt());
    }
}
