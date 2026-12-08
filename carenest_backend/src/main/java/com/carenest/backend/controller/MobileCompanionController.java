package com.carenest.backend.controller;

import com.carenest.backend.dto.request.UpdateCompanionSettingRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.CompanionOptionsResponse;
import com.carenest.backend.dto.response.CompanionSessionResponse;
import com.carenest.backend.dto.response.CompanionSettingResponse;
import com.carenest.backend.dto.response.VoicePreviewResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CompanionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/companion/elders/{elderId}")
@Tag(name = "AI Companion (Mobile)")
@SecurityRequirement(name = "bearerAuth")
public class MobileCompanionController {
    private static final String UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final CompanionService service;

    @GetMapping("/options")
    @Operation(summary = "List published prompt templates and active TTS voices for an elder")
    public ApiResponse<CompanionOptionsResponse> getOptions(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_PATTERN) String elderId) {
        return ApiResponse.ok(service.getOptions(actor, elderId));
    }

    @GetMapping("/settings")
    @Operation(summary = "Read or initialize AI companion settings for an elder")
    public ApiResponse<CompanionSettingResponse> getSettings(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_PATTERN) String elderId) {
        return ApiResponse.ok(service.getSettings(actor, elderId));
    }

    @PutMapping("/settings")
    @Operation(summary = "Update AI companion settings and sync role title to smartwatch")
    public ApiResponse<CompanionSettingResponse> updateSettings(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_PATTERN) String elderId,
            @Valid @RequestBody UpdateCompanionSettingRequest request) {
        return ApiResponse.ok(service.updateSettings(actor, elderId, request));
    }

    @PostMapping("/settings/preview")
    @Operation(summary = "Synthesize a greeting preview using the configured voice profile")
    public ApiResponse<VoicePreviewResponse> previewVoice(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_PATTERN) String elderId) {
        return ApiResponse.ok(service.previewVoice(actor, elderId));
    }

    @GetMapping("/sessions")
    @Operation(summary = "List AI companion conversation sessions for an elder")
    public ApiResponse<List<CompanionSessionResponse>> listSessions(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_PATTERN) String elderId) {
        return ApiResponse.ok(service.listSessions(actor, elderId));
    }
}
