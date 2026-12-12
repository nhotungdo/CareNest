package com.carenest.backend.service;

import com.carenest.backend.dto.request.EndVoiceSupportRequest;
import com.carenest.backend.dto.request.RequestVoiceSupportRequest;
import com.carenest.backend.dto.request.SendVoiceSupportMessageRequest;
import com.carenest.backend.dto.response.VoiceSupportSessionResponse;
import com.carenest.backend.enums.VoiceSupportStatus;
import com.carenest.backend.security.CustomUserDetails;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

public interface VoiceSupportService {
    record VoiceAudioPayload(Resource resource, String contentType, String filename) {}

    List<VoiceSupportSessionResponse> list(CustomUserDetails actor, String elderId, VoiceSupportStatus status);

    VoiceSupportSessionResponse getActiveForElder(CustomUserDetails actor, String elderId);

    VoiceSupportSessionResponse getDetail(CustomUserDetails actor, String id);

    VoiceSupportSessionResponse requestSupport(CustomUserDetails actor, RequestVoiceSupportRequest request);

    VoiceSupportSessionResponse accept(CustomUserDetails actor, String id);

    VoiceSupportSessionResponse sendMessage(CustomUserDetails actor, String id, SendVoiceSupportMessageRequest request);

    VoiceSupportSessionResponse sendVoiceClip(
            CustomUserDetails actor,
            String id,
            MultipartFile audio,
            String messageText,
            Integer audioDurationSec);

    VoiceAudioPayload getMessageAudio(CustomUserDetails actor, String messageId);

    VoiceSupportSessionResponse endSession(CustomUserDetails actor, String id, EndVoiceSupportRequest request);

    VoiceSupportSessionResponse escalateToAlert(CustomUserDetails actor, String id, EndVoiceSupportRequest request);
}
