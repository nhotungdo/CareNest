package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.CaregiverDocResponse;
import com.carenest.backend.exception.NotImplementedException;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CaregiverDocService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CaregiverDocServiceImpl implements CaregiverDocService {
    @Override
    public CaregiverDocResponse get(CustomUserDetails actor, String id) {
        throw new NotImplementedException();
    }
}
