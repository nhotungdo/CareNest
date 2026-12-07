package com.carenest.backend.service;

import com.carenest.backend.dto.response.ProblemSolvingResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface ProblemSolvingService {
    ProblemSolvingResponse get(CustomUserDetails actor, String id);
}
