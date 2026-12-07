package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.ProblemSolvingResponse;
import com.carenest.backend.exception.NotImplementedException;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ProblemSolvingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ProblemSolvingServiceImpl implements ProblemSolvingService {
    @Override
    public ProblemSolvingResponse get(CustomUserDetails actor, String id) {
        throw new NotImplementedException();
    }
}
