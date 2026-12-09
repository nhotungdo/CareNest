package com.carenest.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VoiceVerificationReplyRequest(
        @NotBlank @Size(max = 30) String outcome,
        @Size(max = 500) String replyText) {}
