package com.carenest.backend.service;

import com.carenest.backend.dto.request.AdminPromptTemplateRequest;
import com.carenest.backend.dto.response.PromptTemplateResponse;
import com.carenest.backend.dto.response.VoiceProfileResponse;
import com.carenest.backend.security.CustomUserDetails;
import java.util.List;

public interface AdminAiConfigService {
    List<VoiceProfileResponse> listVoices(CustomUserDetails actor);

    List<PromptTemplateResponse> listPrompts(CustomUserDetails actor);

    PromptTemplateResponse createPrompt(CustomUserDetails actor, AdminPromptTemplateRequest request);

    PromptTemplateResponse updatePrompt(CustomUserDetails actor, String id, AdminPromptTemplateRequest request);
}
