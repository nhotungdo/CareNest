package com.carenest.backend.service;

import com.carenest.backend.dto.request.ReminderRequest;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.ReminderResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface ReminderService {
    PageResponse<ReminderResponse> list(CustomUserDetails actor, String elderId, int page, int size);

    ReminderResponse get(CustomUserDetails actor, String id);

    ReminderResponse create(CustomUserDetails actor, ReminderRequest request);

    ReminderResponse update(CustomUserDetails actor, String id, ReminderRequest request);

    ReminderResponse toggle(CustomUserDetails actor, String id, boolean active);

    void delete(CustomUserDetails actor, String id);
}
