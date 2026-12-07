package com.carenest.backend.service;

import com.carenest.backend.dto.response.ElderResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface ElderService {
    PageResponse<ElderResponse> list(CustomUserDetails actor, int page, int size);
}
