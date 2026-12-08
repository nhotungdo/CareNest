package com.carenest.backend.controller;

import com.carenest.backend.dto.request.AdminPromptTemplateRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.PromptTemplateResponse;
import com.carenest.backend.dto.response.VoiceProfileResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.AdminAiConfigService;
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
@RequestMapping("/api/v1/admin/ai")
@Tag(name = "AI Companion (Admin)")
@SecurityRequirement(name = "bearerAuth")
public class AdminPromptConfigController {
    private static final String UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final AdminAiConfigService service;

    @GetMapping("/voices")
    @Operation(summary = "List all configured TTS voice profiles")
    public ApiResponse<List<VoiceProfileResponse>> listVoices(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(service.listVoices(actor));
    }

    @GetMapping("/prompts")
    @Operation(summary = "List all AI prompt templates")
    public ApiResponse<List<PromptTemplateResponse>> listPrompts(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(service.listPrompts(actor));
    }

    @PostMapping("/prompts")
    @Operation(summary = "Create a new AI prompt template")
    public ApiResponse<PromptTemplateResponse> createPrompt(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody AdminPromptTemplateRequest request) {
        return ApiResponse.ok(service.createPrompt(actor, request));
    }

    @PutMapping("/prompts/{id}")
    @Operation(summary = "Update an existing AI prompt template and bump version")
    public ApiResponse<PromptTemplateResponse> updatePrompt(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_PATTERN) String id,
            @Valid @RequestBody AdminPromptTemplateRequest request) {
        return ApiResponse.ok(service.updatePrompt(actor, id, request));
    }
}
