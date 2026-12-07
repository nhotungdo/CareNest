package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.CameraResponse;
import com.carenest.backend.exception.NotImplementedException;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CameraService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CameraServiceImpl implements CameraService {
    @Override
    public CameraResponse get(CustomUserDetails actor, String id) {
        throw new NotImplementedException();
    }
}
