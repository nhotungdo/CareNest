package com.carenest.backend.controller;

import com.carenest.backend.dto.request.AutoLoginRequest;
import com.carenest.backend.dto.request.LoginOtpSendRequest;
import com.carenest.backend.dto.request.LoginOtpVerifyRequest;
import com.carenest.backend.dto.request.LoginRequest;
import com.carenest.backend.dto.request.OtpSendRequest;
import com.carenest.backend.dto.request.OtpVerifyRequest;
import com.carenest.backend.dto.request.RegisterRequest;
import com.carenest.backend.dto.request.WatchLoginRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.AuthResponse;
import com.carenest.backend.dto.response.CurrentAccountResponse;
import com.carenest.backend.dto.response.OtpSendResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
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
    @Operation(summary = "Sign in using the identifier and password for the selected account type")
    public ApiResponse<AuthResponse> login(
            @Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok(service.login(request));
    }

    @PostMapping("/auto-login")
    @Operation(summary = "Sign in by identifier and password, auto-resolving role within WEB or MOBILE channel")
    public ApiResponse<AuthResponse> autoLogin(
            @Valid @RequestBody AutoLoginRequest request) {
        return ApiResponse.ok(service.autoLogin(request));
    }

    @PostMapping("/watch-login")
    @Operation(summary = "Sign in on Wear OS smartwatch using elderly phone number only")
    public ApiResponse<AuthResponse> watchLogin(
            @Valid @RequestBody WatchLoginRequest request) {
        return ApiResponse.ok(service.watchLogin(request));
    }

    @PostMapping("/login/send-otp")
    @Operation(summary = "Verify credentials and print a random 6-digit login OTP to Visual Studio Code Backend Terminal")
    public ApiResponse<OtpSendResponse> sendLoginOtp(
            @Valid @RequestBody LoginOtpSendRequest request) {
        return ApiResponse.ok(service.sendLoginOtp(request));
    }

    @PostMapping("/login/verify-otp")
    @Operation(summary = "Verify the 6-digit login OTP from VS Code Terminal and issue JWT")
    public ApiResponse<AuthResponse> verifyLoginOtp(
            @Valid @RequestBody LoginOtpVerifyRequest request) {
        return ApiResponse.ok(service.verifyLoginOtp(request));
    }

    @PostMapping("/send-otp")
    @Operation(summary = "Generate a random 6-digit registration OTP and print to Visual Studio Code Backend Terminal")
    public ApiResponse<OtpSendResponse> sendOtp(
            @Valid @RequestBody OtpSendRequest request) {
        return ApiResponse.ok(service.sendOtp(request));
    }

    @PostMapping("/verify-otp")
    @Operation(summary = "Verify the 6-digit registration OTP code issued for the phone number")
    public ApiResponse<Boolean> verifyOtp(
            @Valid @RequestBody OtpVerifyRequest request) {
        return ApiResponse.ok(service.verifyOtp(request));
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Register an elderly care account (with optional family member) or caregiver account with OTP")
    public ApiResponse<AuthResponse> register(
            @Valid @RequestBody RegisterRequest request) {
        return ApiResponse.ok(service.register(request));
    }

    @GetMapping("/me")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Read currently authenticated account summary")
    public ApiResponse<CurrentAccountResponse> me(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(service.me(actor));
    }

    @PostMapping("/logout")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Acknowledge stateless JWT sign-out")
    public ApiResponse<Void> logout(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        service.logout(actor);
        return ApiResponse.ok(null);
    }
}
