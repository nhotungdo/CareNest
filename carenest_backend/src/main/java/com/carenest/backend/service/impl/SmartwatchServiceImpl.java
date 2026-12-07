package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.SmartwatchResponse;
import com.carenest.backend.exception.NotImplementedException;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.SmartwatchService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class SmartwatchServiceImpl implements SmartwatchService {
    @Override
    public SmartwatchResponse get(CustomUserDetails actor, String id) {
        throw new NotImplementedException();
    }
}
