package com.carenest.backend.service;

import com.carenest.backend.dto.response.CameraResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface CameraService {
    CameraResponse get(CustomUserDetails actor, String id);
}
