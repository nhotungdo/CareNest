package com.carenest.backend.service;

import com.carenest.backend.dto.request.DispatchEmergencyRequest;
import com.carenest.backend.dto.request.ResolveAlertRequest;
import com.carenest.backend.dto.request.SosTriggerRequest;
import com.carenest.backend.dto.request.VoiceVerificationReplyRequest;
import com.carenest.backend.dto.request.VoiceVerificationRequest;
import com.carenest.backend.dto.response.EmergencyAlertDetailResponse;
import com.carenest.backend.dto.response.EmergencyAlertResponse;
import com.carenest.backend.dto.response.EmergencyDispatchLogResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.PendingVerificationResponse;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.security.CustomUserDetails;

public interface EmergencyAlertService {
    PageResponse<EmergencyAlertResponse> list(
            CustomUserDetails actor,
            String elderId,
            AlertStatus status,
            AlertTriggerSource triggerSource,
            int page,
            int size);

    EmergencyAlertDetailResponse getDetail(CustomUserDetails actor, String id);

    EmergencyAlertResponse triggerSos(CustomUserDetails actor, SosTriggerRequest request);

    EmergencyAlertResponse acknowledge(CustomUserDetails actor, String id);

    PendingVerificationResponse sendVoiceVerification(
            CustomUserDetails actor, String alertId, VoiceVerificationRequest request);

    PendingVerificationResponse getPendingVerification(CustomUserDetails actor, String elderId);

    PendingVerificationResponse replyVoiceVerification(
            CustomUserDetails actor, String alertId, VoiceVerificationReplyRequest request);

    EmergencyDispatchLogResponse dispatchEmergency(
            CustomUserDetails actor, String alertId, DispatchEmergencyRequest request);

    EmergencyAlertResponse resolve(CustomUserDetails actor, String id, ResolveAlertRequest request);
}
