package com.carenest.backend.service;

import com.carenest.backend.dto.request.UpdateCompanionSettingRequest;
import com.carenest.backend.dto.response.CompanionOptionsResponse;
import com.carenest.backend.dto.response.CompanionSessionResponse;
import com.carenest.backend.dto.response.CompanionSettingResponse;
import com.carenest.backend.dto.response.VoicePreviewResponse;
import com.carenest.backend.dto.response.WatchTurnResponse;
import com.carenest.backend.security.CustomUserDetails;
import java.util.List;

public interface CompanionService {
    CompanionOptionsResponse getOptions(CustomUserDetails actor, String elderId);

    CompanionSettingResponse getSettings(CustomUserDetails actor, String elderId);

    CompanionSettingResponse updateSettings(CustomUserDetails actor, String elderId, UpdateCompanionSettingRequest request);

    VoicePreviewResponse previewVoice(CustomUserDetails actor, String elderId);

    List<CompanionSessionResponse> listSessions(CustomUserDetails actor, String elderId);

    CompanionSessionResponse startSession(CustomUserDetails actor, String elderId, String smartwatchId, String triggerType);

    WatchTurnResponse processVoiceTurn(
            CustomUserDetails actor, String sessionId, byte[] audioBytes, String textOverride, boolean forceSos);

    String transcribeWatchAudio(CustomUserDetails actor, byte[] audioBytes);

    CompanionSessionResponse endSession(CustomUserDetails actor, String sessionId);
}
