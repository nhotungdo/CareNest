package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.ReminderRequest;
import com.carenest.backend.dto.response.ReminderResponse;
import com.carenest.backend.exception.NotImplementedException;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ReminderService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ReminderServiceImpl implements ReminderService {
    @Override
    public ReminderResponse get(CustomUserDetails actor, String id) {
        throw new NotImplementedException();
    }

    @Override
    public ReminderResponse create(CustomUserDetails actor, ReminderRequest request) {
        throw new NotImplementedException();
    }
}
