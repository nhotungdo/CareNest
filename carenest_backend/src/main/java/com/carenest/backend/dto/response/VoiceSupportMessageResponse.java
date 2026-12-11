package com.carenest.backend.dto.response;

import com.carenest.backend.enums.VoiceMessageSenderRole;
import java.time.LocalDateTime;

public record VoiceSupportMessageResponse(
        String id,
        String sessionId,
        VoiceMessageSenderRole senderRole,
        String senderName,
        String messageText,
        Integer audioDurationSec,
        Boolean hasAudio,
        String audioMimeType,
        String audioUrl,
        LocalDateTime createdAt
) {}
