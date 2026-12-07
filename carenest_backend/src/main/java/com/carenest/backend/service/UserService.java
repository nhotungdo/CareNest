package com.carenest.backend.service;

import com.carenest.backend.dto.request.UpdateUserRequest;
import com.carenest.backend.dto.response.UserResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface UserService {
    UserResponse current(CustomUserDetails actor);

    UserResponse update(CustomUserDetails actor, UpdateUserRequest request);
}
