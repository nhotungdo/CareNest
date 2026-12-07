package com.carenest.backend.controller;

import com.carenest.backend.dto.request.UpdateUserRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.UserResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/users")
@Tag(name = "Users")
@SecurityRequirement(name = "bearerAuth")
public class UserController {
    private final UserService service;

    @GetMapping("/me")
    @Operation(summary = "Get the signed-in user's profile")
    public ApiResponse<UserResponse> current(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(service.current(actor));
    }

    @PutMapping("/me")
    @Operation(summary = "Update", description = "Authorization is pending. The route remains denied and the service placeholder returns HTTP 501 if enabled.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied")
    public ApiResponse<UserResponse> update(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody UpdateUserRequest request) {
        return ApiResponse.ok(service.update(actor, request));
    }
}
