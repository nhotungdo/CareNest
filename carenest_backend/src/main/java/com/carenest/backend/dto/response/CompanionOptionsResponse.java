package com.carenest.backend.dto.response;

import java.util.List;

public record CompanionOptionsResponse(
        List<PromptTemplateResponse> templates,
        List<VoiceProfileResponse> voices) {}
