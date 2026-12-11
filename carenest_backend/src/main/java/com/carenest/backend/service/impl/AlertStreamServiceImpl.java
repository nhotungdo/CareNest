package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.EmergencyAlertResponse;
import com.carenest.backend.service.AlertStreamService;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Slf4j
@Service
public class AlertStreamServiceImpl implements AlertStreamService {
    private static final long STREAM_TIMEOUT_MS = 30 * 60 * 1000L;

    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

    /**
     * Đăng ký một kết nối Server-Sent Events (SSE) mới để nhận cảnh báo thời gian thực không cần tải lại trang.
     */
    @Override
    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError(ex -> emitters.remove(emitter));
        try {
            emitter.send(SseEmitter.event()
                    .name("connected")
                    .data(Map.of("status", "connected", "timestamp", Instant.now().toString())));
        } catch (IOException ex) {
            emitters.remove(emitter);
        }
        return emitter;
    }

    /**
     * Phát sự kiện cảnh báo (tạo mới, gộp trùng, tiếp nhận, đã đóng) tới toàn bộ các trạm trực đang kết nối SSE;
     * tự động loại bỏ các kết nối đã ngắt.
     */
    @Override
    public void broadcast(String eventType, EmergencyAlertResponse alert) {
        broadcastEvent(eventType, alert, null);
    }

    @Override
    public void broadcastEvent(String eventType, EmergencyAlertResponse alert, Object detail) {
        Map<String, Object> payload = detail == null
                ? Map.of("type", eventType, "alert", alert, "timestamp", Instant.now().toString())
                : Map.of("type", eventType, "alert", alert, "detail", detail, "timestamp", Instant.now().toString());
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name(eventType).data(payload));
            } catch (IOException ex) {
                log.debug("Removing disconnected SSE alert subscriber");
                emitters.remove(emitter);
            }
        }
    }

    @Override
    public void broadcastCustomEvent(String eventType, Object payload) {
        Map<String, Object> envelope = Map.of(
                "type", eventType,
                "payload", payload,
                "timestamp", Instant.now().toString());
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name(eventType).data(envelope));
            } catch (IOException ex) {
                log.debug("Removing disconnected SSE subscriber");
                emitters.remove(emitter);
            }
        }
    }
}
