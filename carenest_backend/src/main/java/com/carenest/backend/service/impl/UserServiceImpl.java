package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.UpdateUserRequest;
import com.carenest.backend.dto.response.UserResponse;
import com.carenest.backend.entity.User;
import com.carenest.backend.exception.NotImplementedException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.UserRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserServiceImpl implements UserService {
    private final UserRepository repository;

    @Override
    public UserResponse current(CustomUserDetails actor) {
        return repository.findById(actor.id()).map(this::toResponse)
                .orElseThrow(ResourceNotFoundException::new);
    }

    @Override
    public UserResponse update(CustomUserDetails actor, UpdateUserRequest request) {
        throw new NotImplementedException();
    }

    private UserResponse toResponse(User entity) {
        return new UserResponse(
                entity.getId(),
                entity.getFullName(),
                entity.getPhone(),
                entity.getEmail(),
                entity.getRole(),
                entity.getAvatarUrl(),
                entity.getDateOfBirth(),
                entity.getAddress(),
                entity.getIsActive(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }
}
