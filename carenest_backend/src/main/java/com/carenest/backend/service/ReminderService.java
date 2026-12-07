package com.carenest.backend.service;

import com.carenest.backend.dto.request.ReminderRequest;
import com.carenest.backend.dto.response.ReminderResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface ReminderService {
    ReminderResponse get(CustomUserDetails actor, String id);

    ReminderResponse create(CustomUserDetails actor, ReminderRequest request);
}
