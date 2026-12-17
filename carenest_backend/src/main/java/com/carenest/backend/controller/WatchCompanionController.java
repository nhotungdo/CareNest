package com.carenest.backend.controller;

import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.CompanionSessionResponse;
import com.carenest.backend.dto.response.CompanionSettingResponse;
import com.carenest.backend.dto.response.WatchTurnResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CompanionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/watch/companion")
@Tag(name = "AI Companion (Watch)")
@SecurityRequirement(name = "bearerAuth")
public class WatchCompanionController {
    private static final String UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final CompanionService service;

    @GetMapping("/bootstrap")
    @Operation(summary = "Load active AI companion settings for watch bootstrap")
    public ApiResponse<CompanionSettingResponse> bootstrap(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam @Pattern(regexp = UUID_PATTERN) String elderId) {
        return ApiResponse.ok(service.getSettings(actor, elderId));
    }

    @PostMapping("/sessions")
    @Operation(summary = "Start a smartwatch AI voice companion session")
    public ApiResponse<CompanionSessionResponse> startSession(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam @Pattern(regexp = UUID_PATTERN) String elderId,
            @RequestParam(required = false) @Pattern(regexp = UUID_PATTERN) String smartwatchId,
            @RequestParam(defaultValue = "MANUAL_PTT") @Size(max = 30) String triggerType) {
        return ApiResponse.ok(service.startSession(actor, elderId, smartwatchId, triggerType));
    }

    @PostMapping(value = "/sessions/{sessionId}/turns/voice", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Process one voice or text turn on the smartwatch and detect emergency SOS")
    public ApiResponse<WatchTurnResponse> sendVoiceTurn(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_PATTERN) String sessionId,
            @RequestPart(value = "audio", required = false) MultipartFile audio,
            @RequestParam(value = "textOverride", required = false) @Size(max = 1000) String textOverride,
            @RequestParam(value = "forceSos", defaultValue = "false") boolean forceSos) throws IOException {
        byte[] bytes = audio != null ? audio.getBytes() : new byte[0];
        return ApiResponse.ok(service.processVoiceTurn(actor, sessionId, bytes, textOverride, forceSos));
    }

    @PostMapping(value = "/transcribe", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Transcribe smartwatch microphone audio to Vietnamese text")
    public ApiResponse<Map<String, String>> transcribeAudio(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestPart("audio") MultipartFile audio) throws IOException {
        byte[] bytes = audio != null ? audio.getBytes() : new byte[0];
        String transcript = service.transcribeWatchAudio(actor, bytes);
        return ApiResponse.ok(Map.of("transcript", transcript != null ? transcript : ""));
    }

    @PostMapping("/sessions/{sessionId}/end")
    @Operation(summary = "End an active AI companion session")
    public ApiResponse<CompanionSessionResponse> endSession(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_PATTERN) String sessionId) {
        return ApiResponse.ok(service.endSession(actor, sessionId));
    }
}
