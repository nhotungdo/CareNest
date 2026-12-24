package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.EmergencyAlertResponse;
import com.carenest.backend.dto.response.VoiceSupportSessionResponse;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.AlertStreamService;
import com.carenest.backend.service.StaffAttendanceService;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Slf4j
@Service
public class AlertStreamServiceImpl implements AlertStreamService {
    private static final long STREAM_TIMEOUT_MS = 30 * 60 * 1000L;

    private record Subscriber(SseEmitter emitter, String userId, UserRole role) {}

    private final List<Subscriber> subscribers = new CopyOnWriteArrayList<>();

    @Autowired(required = false)
    private StaffAttendanceService staffAttendanceService;

    @Autowired(required = false)
    private ElderRepository elderRepository;

    /**
     * Đăng ký một kết nối Server-Sent Events (SSE) mới để nhận cảnh báo thời gian thực không cần tải lại trang.
     */
    @Override
    public SseEmitter subscribe() {
        return subscribe(null);
    }

    @Override
    public SseEmitter subscribe(CustomUserDetails actor) {
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        Subscriber sub = new Subscriber(
                emitter,
                actor == null ? null : actor.id(),
                actor == null ? null : actor.role());
        subscribers.add(sub);
        emitter.onCompletion(() -> subscribers.remove(sub));
        emitter.onTimeout(() -> subscribers.remove(sub));
        emitter.onError(ex -> subscribers.remove(sub));
        try {
            emitter.send(SseEmitter.event()
                    .name("connected")
                    .data(Map.of("status", "connected", "timestamp", Instant.now().toString())));
        } catch (IOException ex) {
            subscribers.remove(sub);
        }
        return emitter;
    }

    private boolean canReceiveAlert(Subscriber sub, EmergencyAlertResponse alert) {
        if (alert == null || alert.elderId() == null) {
            return true;
        }
        if (sub.role() == UserRole.FAMILY_MEMBER) {
            return elderRepository != null && elderRepository.existsByIdAndGuardianId(alert.elderId(), sub.userId());
        }
        if (sub.role() == UserRole.STAFF && staffAttendanceService != null) {
            return staffAttendanceService.getActiveShiftElderIds(sub.userId()).contains(alert.elderId());
        }
        return true;
    }

    /**
     * Phát sự kiện cảnh báo (tạo mới, gộp trùng, tiếp nhận, đã đóng) tới đúng Staff có ca trực quản lý hộ đó (hoặc Manager).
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
        for (Subscriber sub : subscribers) {
            if (!canReceiveAlert(sub, alert)) {
                continue;
            }
            try {
                sub.emitter().send(SseEmitter.event().name(eventType).data(payload));
            } catch (IOException ex) {
                log.debug("Removing disconnected SSE alert subscriber");
                subscribers.remove(sub);
            }
        }
    }

    private boolean canReceiveCustomEvent(Subscriber sub, String eventType, Object payload) {
        if (eventType == null || !eventType.startsWith("voice.")) {
            return true;
        }
        if (sub.role() == UserRole.FAMILY_MEMBER) {
            return false;
        }
        if (sub.role() != UserRole.STAFF) {
            return true;
        }
        if (!(payload instanceof VoiceSupportSessionResponse dto)) {
            return true;
        }
        if (dto.handledByStaffId() != null) {
            return dto.handledByStaffId().equals(sub.userId());
        }
        return staffAttendanceService == null
                || (dto.elderId() != null
                        && staffAttendanceService.getActiveShiftElderIds(sub.userId()).contains(dto.elderId()));
    }

    @Override
    public void broadcastCustomEvent(String eventType, Object payload) {
        Map<String, Object> envelope = Map.of(
                "type", eventType,
                "payload", payload,
                "timestamp", Instant.now().toString());
        for (Subscriber sub : subscribers) {
            if (!canReceiveCustomEvent(sub, eventType, payload)) {
                continue;
            }
            try {
                sub.emitter().send(SseEmitter.event().name(eventType).data(envelope));
            } catch (IOException ex) {
                log.debug("Removing disconnected SSE subscriber");
                subscribers.remove(sub);
            }
        }
    }
}
