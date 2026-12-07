package com.carenest.backend.service;

import com.carenest.backend.dto.request.LoginRequest;
import com.carenest.backend.dto.request.RegisterRequest;
import com.carenest.backend.dto.response.AuthResponse;

public interface AuthService {
    AuthResponse login(LoginRequest request);

    void register(RegisterRequest request);
}
