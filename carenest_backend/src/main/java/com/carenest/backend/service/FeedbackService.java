package com.carenest.backend.service;

import com.carenest.backend.dto.response.FeedbackResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.enums.FeedbackCategory;
import com.carenest.backend.security.CustomUserDetails;

public interface FeedbackService {
    FeedbackResponse get(CustomUserDetails actor, String id);

    PageResponse<FeedbackResponse> list(CustomUserDetails actor, FeedbackCategory category, int page, int size);

    FeedbackResponse acknowledge(CustomUserDetails actor, String id);
}
