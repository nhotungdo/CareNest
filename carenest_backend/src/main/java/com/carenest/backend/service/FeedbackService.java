package com.carenest.backend.service;

import com.carenest.backend.dto.response.FeedbackResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface FeedbackService {
    FeedbackResponse get(CustomUserDetails actor, String id);
}
