package com.carenest.backend.service;

import com.carenest.backend.dto.response.NotificationResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface NotificationService {
    PageResponse<NotificationResponse> list(CustomUserDetails actor, Boolean read, int page, int size);

    NotificationResponse markRead(CustomUserDetails actor, Long id);
}
