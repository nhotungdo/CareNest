package com.carenest.backend.service;

import com.carenest.backend.dto.response.EmergencyAlertResponse;
import com.carenest.backend.security.CustomUserDetails;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

public interface AlertStreamService {
    SseEmitter subscribe();
    default SseEmitter subscribe(CustomUserDetails actor) {
        return subscribe();
    }
    void broadcast(String eventType, EmergencyAlertResponse alert);
    void broadcastEvent(String eventType, EmergencyAlertResponse alert, Object detail);
    void broadcastCustomEvent(String eventType, Object payload);
}

