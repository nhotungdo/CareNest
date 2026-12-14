package com.carenest.backend.service;

import com.carenest.backend.dto.request.AutoLoginRequest;
import com.carenest.backend.dto.request.ForgotPasswordOtpRequest;
import com.carenest.backend.dto.request.LoginOtpSendRequest;
import com.carenest.backend.dto.request.LoginOtpVerifyRequest;
import com.carenest.backend.dto.request.LoginRequest;
import com.carenest.backend.dto.request.OtpSendRequest;
import com.carenest.backend.dto.request.OtpVerifyRequest;
import com.carenest.backend.dto.request.RegisterRequest;
import com.carenest.backend.dto.request.ResetPasswordRequest;
import com.carenest.backend.dto.request.WatchLoginRequest;
import com.carenest.backend.dto.response.AuthResponse;
import com.carenest.backend.dto.response.CurrentAccountResponse;
import com.carenest.backend.dto.response.MyPermissionsResponse;
import com.carenest.backend.dto.response.OtpSendResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface AuthService {
    AuthResponse login(LoginRequest request);

    AuthResponse autoLogin(AutoLoginRequest request);

    AuthResponse watchLogin(WatchLoginRequest request);

    OtpSendResponse sendLoginOtp(LoginOtpSendRequest request);

    AuthResponse verifyLoginOtp(LoginOtpVerifyRequest request);

    OtpSendResponse sendOtp(OtpSendRequest request);

    boolean verifyOtp(OtpVerifyRequest request);

    AuthResponse register(RegisterRequest request);

    OtpSendResponse sendForgotPasswordOtp(ForgotPasswordOtpRequest request);

    boolean verifyForgotPasswordOtp(OtpVerifyRequest request);

    void resetPassword(ResetPasswordRequest request);

    CurrentAccountResponse me(CustomUserDetails actor);

    MyPermissionsResponse myPermissions(CustomUserDetails actor);

    void logout(CustomUserDetails actor);
}
