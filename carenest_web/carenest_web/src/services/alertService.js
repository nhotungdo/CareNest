import { ApiError, API_BASE_URL, USE_MOCK, apiRequest } from './apiClient.js';
import { findResponsibleStaffForElderly } from './shiftService.js';

const DEDUP_WINDOW_MS = 120 * 1000; // 120 giây chống spam nút SOS (UC-15)
const SEVERITY_RANK = { CRITICAL: 4, HIGH: 3, MEDIUM: 2, LOW: 1 };

const STATUS_PRIORITY = {
  NEW: 4,
  ACKNOWLEDGED: 3,
  IN_PROGRESS: 2,
  RESOLVED: 1,
  FALSE_ALARM: 0,
};

const listeners = new Set();

/**
 * Đăng ký nhận cảnh báo thời gian thực: dùng SSE (/emergency-alerts/stream) khi nối Backend
 * hoặc Event Bus nội bộ khi chạy chế độ Mock.
 */
export function subscribeLiveAlerts(listener) {
  if (!USE_MOCK && typeof EventSource !== 'undefined') {
    const es = new EventSource(`${API_BASE_URL}/emergency-alerts/stream`);
    es.onmessage = (evt) => {
      try {
        listener(JSON.parse(evt.data));
      } catch {
        // bỏ qua gói không hợp lệ
      }
    };
    return () => es.close();
  }
  listeners.add(listener);
  return () => listeners.delete(listener);
}

/** Phát sự kiện cảnh báo nội bộ tới tất cả màn hình đang lắng nghe (chế độ Mock). */
export function emitLiveAlertEvent(event) {
  listeners.forEach((fn) => {
    try {
      fn(event);
    } catch {
      // bảo vệ vòng lặp sự kiện
    }
  });
}

/**
 * Sắp xếp danh sách cảnh báo theo mức ưu tiên: trạng thái đang mở (NEW → ACKNOWLEDGED) lên đầu,
 * sau đó theo mức độ nghiêm trọng (CRITICAL → LOW) và thời điểm kích hoạt gần nhất.
 */
export function sortAlertsByPriority(list = []) {
  return [...list].sort((a, b) => {
    const statusDiff = (STATUS_PRIORITY[b.status] ?? 0) - (STATUS_PRIORITY[a.status] ?? 0);
    if (statusDiff !== 0) return statusDiff;
    const sevDiff = (SEVERITY_RANK[b.severity] ?? 0) - (SEVERITY_RANK[a.severity] ?? 0);
    if (sevDiff !== 0) return sevDiff;
    return new Date(b.lastTriggeredAt).getTime() - new Date(a.lastTriggeredAt).getTime();
  });
}

export async function listAlerts(currentAlerts) {
  if (!USE_MOCK) return apiRequest('/emergency-alerts');
  return sortAlertsByPriority(currentAlerts);
}

export async function getAlertById(id, currentAlerts) {
  if (!USE_MOCK) return apiRequest(`/emergency-alerts/${id}`);
  const found = currentAlerts.find((a) => a.id === id);
  if (!found) throw new ApiError(404, 'Không tìm thấy cảnh báo này.');
  return found;
}

/**
 * Tiếp nhận xử lý và khóa cảnh báo (Acknowledge) cho Staff hiện tại;
 * ném lỗi 409 nếu cảnh báo đã bị Staff khác tiếp nhận trước đó (chống double-claim).
 */
export async function acknowledgeAlert(id, staff, currentAlerts) {
  const target = currentAlerts.find((a) => a.id === id);
  if (!target) throw new ApiError(404, 'Không tìm thấy cảnh báo.');
  if (!staff) throw new ApiError(403, 'Không xác định được nhân viên đang đăng nhập.');

  // Chống double-claim (UC-16): nếu đã có nhân viên khác tiếp nhận -> trả 409 Conflict
  if (target.status !== 'NEW') {
    if (target.acknowledgedById && target.acknowledgedById !== staff.id) {
      throw new ApiError(
        409,
        `Cảnh báo đã được ${target.acknowledgedBy} tiếp nhận xử lý trước đó. Không thể nhận trùng.`
      );
    }
    if (target.status === 'RESOLVED' || target.status === 'FALSE_ALARM') {
      throw new ApiError(409, 'Cảnh báo này đã được đóng.');
    }
    return target;
  }

  if (!USE_MOCK) {
    return apiRequest(`/emergency-alerts/${id}/acknowledge`, { method: 'PATCH' });
  }

  const now = new Date().toISOString();
  const actorLabel = `${staff.fullName} (${staff.staffCode})`;
  const updated = {
    ...target,
    status: 'ACKNOWLEDGED',
    assignedStaffId: target.assignedStaffId || staff.id,
    acknowledgedBy: actorLabel,
    acknowledgedById: staff.id,
    acknowledgedAt: now,
    timeline: [
      ...target.timeline,
      { at: now, actor: actorLabel, text: 'Đã tiếp nhận xử lý sự cố (Acknowledge) và khóa quyền xử lý.' },
    ],
  };

  emitLiveAlertEvent({ type: 'ALERT_ACKNOWLEDGED', alert: updated });
  return updated;
}

/** Đóng cảnh báo với trạng thái RESOLVED (an toàn) hoặc FALSE_ALARM (báo động giả) kèm ghi chú. */
export async function resolveAlert(id, nextStatus, note, staff, currentAlerts) {
  const target = currentAlerts.find((a) => a.id === id);
  if (!target) throw new ApiError(404, 'Không tìm thấy cảnh báo.');
  if (!['RESOLVED', 'FALSE_ALARM'].includes(nextStatus)) {
    throw new ApiError(400, 'Trạng thái đóng cảnh báo không hợp lệ.');
  }

  if (!USE_MOCK) {
    return apiRequest(`/emergency-alerts/${id}/resolve`, {
      method: 'PATCH',
      body: {
        actionTaken: nextStatus === 'FALSE_ALARM' ? 'FALSE_ALARM' : 'VERIFYING',
        resolutionNote: note,
      },
    });
  }

  const now = new Date().toISOString();
  const actorLabel = staff ? `${staff.fullName} (${staff.staffCode})` : 'Nhân viên trực';
  const label = nextStatus === 'FALSE_ALARM' ? 'Đánh dấu báo động giả (False Alarm)' : 'Xác nhận đã xử lý an toàn (Resolved)';
  const updated = {
    ...target,
    status: nextStatus,
    acknowledgedBy: target.acknowledgedBy || actorLabel,
    acknowledgedById: target.acknowledgedById || staff?.id || null,
    acknowledgedAt: target.acknowledgedAt || now,
    timeline: [
      ...target.timeline,
      { at: now, actor: actorLabel, text: `${label}${note ? `: ${note}` : '.'}` },
    ],
  };

  emitLiveAlertEvent({ type: 'ALERT_RESOLVED', alert: updated });
  return updated;
}

/** Ghi bổ sung một mốc thao tác của nhân viên vào dòng thời gian (Incident Timeline) của sự cố. */
export async function appendAlertNote(id, actionText, staff, currentAlerts) {
  const target = currentAlerts.find((a) => a.id === id);
  if (!target) throw new ApiError(404, 'Không tìm thấy cảnh báo.');
  const now = new Date().toISOString();
  const actorLabel = staff ? `${staff.fullName} (${staff.staffCode})` : 'Nhân viên trực';
  return {
    ...target,
    timeline: [...target.timeline, { at: now, actor: actorLabel, text: actionText }],
  };
}

/**
 * Kích hoạt cảnh báo SOS / Không phản hồi / Fixture AI:
 * - Gộp trùng lặp (Deduplication) trong cửa sổ 120 giây cho WATCH_SOS và NO_RESPONSE (tăng occurrenceCount).
 * - Tự động định tuyến tới Staff đang phụ trách người cao tuổi theo lịch ca trực.
 */
export async function triggerEmergencyEvent(
  { elderlyId, sourceType = 'WATCH_SOS', isSimulated = true, customVitals = null, note = '' },
  { alerts = [], shifts = [], staffs = [], families = [] }
) {
  const elder = families.find((f) => f.id === elderlyId);
  if (!elder) throw new ApiError(404, 'Không tìm thấy hồ sơ người cao tuổi.');

  if (!USE_MOCK) {
    const mappedSource = sourceType === 'WATCH_VITAL' ? 'WATCH_VITAL_VIOLATION' : sourceType;
    return apiRequest('/emergency-alerts/sos', {
      method: 'POST',
      body: {
        elderId: elderlyId,
        triggerSource: mappedSource,
        isSimulated,
        description: note || null,
      },
    });
  }

  const nowMs = Date.now();
  const nowIso = new Date(nowMs).toISOString();

  // UC-15: Chống trùng lặp (Deduplication trong cửa sổ 120s cho WATCH_SOS / NO_RESPONSE đang mở)
  if (sourceType === 'WATCH_SOS' || sourceType === 'NO_RESPONSE') {
    const duplicate = alerts.find(
      (a) =>
        a.elderlyId === elderlyId &&
        a.sourceType === sourceType &&
        (a.status === 'NEW' || a.status === 'ACKNOWLEDGED') &&
        nowMs - new Date(a.lastTriggeredAt).getTime() <= DEDUP_WINDOW_MS
    );
    if (duplicate) {
      const nextCount = (duplicate.occurrenceCount || 1) + 1;
      const merged = {
        ...duplicate,
        occurrenceCount: nextCount,
        lastTriggeredAt: nowIso,
        timeline: [
          ...duplicate.timeline,
          {
            at: nowIso,
            actor: isSimulated ? 'Bộ giả lập [SIMULATED]' : 'Đồng hồ AI',
            text: `Gộp tín hiệu ${sourceType} lặp lại trong cửa sổ 120 giây (occurrence_count = ${nextCount}).`,
          },
        ],
      };
      emitLiveAlertEvent({ type: 'ALERT_DEDUP', alert: merged });
      return { alert: merged, deduplicated: true };
    }
  }

  // Tự động gán nhân viên theo lịch ca trực hiện tại (UC-37 + UC-15)
  const assignedStaff = findResponsibleStaffForElderly(elderlyId, shifts, staffs);
  const vitals = customVitals || {
    bpm: sourceType === 'WATCH_VITAL' ? 132 : sourceType === 'CAMERA_STROKE' ? 124 : elder.bpm,
    spo2: sourceType === 'WATCH_VITAL' ? 88 : sourceType === 'CAMERA_STROKE' ? 90 : elder.spo2,
    battery: elder.watchBattery ?? 75,
    watchOnline: elder.watchOnline ?? true,
  };

  const presets = {
    WATCH_SOS: {
      severity: 'CRITICAL',
      title: 'Khẩn cấp: Người cao tuổi nhấn nút SOS trên Đồng hồ',
      description:
        note ||
        `${elder.name} vừa kích hoạt nút SOS thủ công từ Đồng hồ đeo tay. Sinh tồn hiện tại: ${vitals.bpm} bpm, SpO2 ${vitals.spo2}%.`,
      actor: isSimulated ? 'Bộ giả lập Watch SOS [SIMULATED]' : 'Đồng hồ AI (SOS)',
    },
    NO_RESPONSE: {
      severity: 'CRITICAL',
      title: 'Khẩn cấp: Không phản hồi xác nhận an toàn (Timeout)',
      description:
        note ||
        `Hệ thống gửi nhắc kiểm tra an toàn trên đồng hồ nhưng ${elder.name} không bấm "Tôi ổn" trong thời gian quy định.`,
      actor: isSimulated ? 'Camera Check Timer [SIMULATED]' : 'Camera Check Timer',
    },
    CAMERA_STROKE: {
      severity: 'CRITICAL',
      title: 'Camera AI: Phát hiện tư thế ngã / dấu hiệu đột quỵ',
      description:
        note ||
        `Camera ${elder.cam} (${elder.room}) phát hiện dấu hiệu mất thăng bằng & bất động >10 giây (độ tin cậy 93%).`,
      actor: isSimulated ? 'Camera AI Fixture [SIMULATED]' : `Camera AI (${elder.cam})`,
    },
    WATCH_VITAL: {
      severity: 'HIGH',
      title: `Đồng hồ AI: Sinh tồn vượt ngưỡng (${vitals.bpm} bpm · SpO2 ${vitals.spo2}%)`,
      description:
        note ||
        `Phát hiện nhịp tim tăng cao ${vitals.bpm} bpm và SpO2 hạ còn ${vitals.spo2}%. Cần kiểm tra và gọi xác minh ngay.`,
      actor: isSimulated ? 'Watch Vital Fixture [SIMULATED]' : 'Đồng hồ AI',
    },
  };

  const p = presets[sourceType] || presets.WATCH_SOS;
  const codeSeq = String(Math.floor(100 + Math.random() * 899));
  const created = {
    id: `ALT-${new Date().getFullYear()}-${codeSeq}`,
    elderlyId,
    sourceType,
    severity: p.severity,
    status: 'NEW',
    occurrenceCount: 1,
    assignedStaffId: assignedStaff?.id || null,
    acknowledgedBy: null,
    acknowledgedById: null,
    acknowledgedAt: null,
    createdAt: nowIso,
    lastTriggeredAt: nowIso,
    isSimulated: Boolean(isSimulated),
    title: p.title,
    description: p.description,
    vitalsSnapshot: vitals,
    cameraInfo: {
      camId: elder.cam,
      room: elder.room,
      confidence: sourceType === 'CAMERA_STROKE' ? 93 : null,
    },
    timeline: [
      { at: nowIso, actor: p.actor, text: p.description },
      {
        at: nowIso,
        actor: 'Hệ thống CareNest',
        text: assignedStaff
          ? `Tự động định tuyến tới nhân viên trực ca: ${assignedStaff.fullName} (${assignedStaff.staffCode}).`
          : 'Chưa có nhân viên trực ca phụ trách — đưa vào hàng đợi chung.',
      },
    ],
  };

  emitLiveAlertEvent({ type: 'ALERT_CREATED', alert: created });
  return { alert: created, deduplicated: false };
}

export function formatTimeHHMM(isoStr) {
  if (!isoStr) return '--:--';
  const d = new Date(isoStr);
  if (Number.isNaN(d.getTime())) return '--:--';
  return d.toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit', second: '2-digit' });
}

export function formatRelativeTime(isoStr) {
  if (!isoStr) return '';
  const diffSec = Math.max(0, Math.floor((Date.now() - new Date(isoStr).getTime()) / 1000));
  if (diffSec < 60) return `${diffSec}s trước`;
  const diffMin = Math.floor(diffSec / 60);
  if (diffMin < 60) return `${diffMin} phút trước`;
  const diffHr = Math.floor(diffMin / 60);
  return `${diffHr} giờ trước`;
}
