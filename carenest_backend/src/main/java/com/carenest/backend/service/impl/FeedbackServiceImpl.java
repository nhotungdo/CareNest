package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.FeedbackResponse;
import com.carenest.backend.exception.NotImplementedException;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.FeedbackService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class FeedbackServiceImpl implements FeedbackService {
    @Override
    public FeedbackResponse get(CustomUserDetails actor, String id) {
        throw new NotImplementedException();
    }
}
