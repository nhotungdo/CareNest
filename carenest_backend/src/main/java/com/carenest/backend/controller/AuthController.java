package com.carenest.backend.controller;

import com.carenest.backend.dto.request.LoginRequest;
import com.carenest.backend.dto.request.RegisterRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.AuthResponse;
import com.carenest.backend.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication")
public class AuthController {
    private final AuthService service;

    @PostMapping("/login")
    @Operation(summary = "Sign in with a phone number and password")
    public ApiResponse<AuthResponse> login(
            @Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok(service.login(request));
    }

    @PostMapping("/register")
    @Operation(summary = "Register an account", description = "Registration returns HTTP 501. Admin requests receive HTTP 403.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "501", description = "Registration pending")
    @ResponseStatus(HttpStatus.CREATED)
    public void register(
            @Valid @RequestBody RegisterRequest request) {
        service.register(request);
    }
}
