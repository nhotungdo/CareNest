package com.carenest.backend.service;

import com.carenest.backend.dto.request.FeedbackCreateRequest;
import com.carenest.backend.dto.request.FeedbackResolveRequest;
import com.carenest.backend.dto.response.FeedbackResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.enums.FeedbackCategory;
import com.carenest.backend.security.CustomUserDetails;

public interface FeedbackService {
    FeedbackResponse get(CustomUserDetails actor, String id);

    PageResponse<FeedbackResponse> list(CustomUserDetails actor, FeedbackCategory category, int page, int size);

    FeedbackResponse create(CustomUserDetails actor, FeedbackCreateRequest request);

    FeedbackResponse acknowledge(CustomUserDetails actor, String id, FeedbackResolveRequest request);

    void deleteResolved(CustomUserDetails actor, String id);

    byte[] downloadArchiveSheet(CustomUserDetails actor);
}
