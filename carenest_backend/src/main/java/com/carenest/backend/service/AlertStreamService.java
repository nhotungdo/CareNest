package com.carenest.backend.service;

import com.carenest.backend.dto.response.EmergencyAlertResponse;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

public interface AlertStreamService {
    SseEmitter subscribe();
    void broadcast(String eventType, EmergencyAlertResponse alert);
    void broadcastEvent(String eventType, EmergencyAlertResponse alert, Object detail);
    void broadcastCustomEvent(String eventType, Object payload);
}

