import { ApiError, API_BASE_URL, USE_MOCK, apiRequest, getAuthToken } from './apiClient.js';
import { findResponsibleStaffForElderly } from './shiftService.js';

const DEDUP_WINDOW_MS = 120 * 1000; // 120 giây chống spam nút SOS
const SEVERITY_RANK = { CRITICAL: 4, HIGH: 3, MEDIUM: 2, LOW: 1 };

const STATUS_PRIORITY = {
  NEW: 4,
  ACKNOWLEDGED: 3,
  IN_PROGRESS: 2,
  RESOLVED: 1,
  FALSE_ALARM: 0,
};

const listeners = new Set();

function mapBackendSource(src) {
  if (src === 'WATCH_VITAL_VIOLATION') return 'WATCH_VITAL';
  return src || 'WATCH_SOS';
}

function mapBackendStatus(st, latestAction = null) {
  if (st === 'PROCESSING') return 'ACKNOWLEDGED';
  if (st === 'RESOLVED' && latestAction === 'FALSE_ALARM') return 'FALSE_ALARM';
  return st || 'NEW';
}

function calcAge(dob) {
  if (!dob) return null;
  const birth = new Date(dob);
  if (Number.isNaN(birth.getTime())) return null;
  const now = new Date();
  let age = now.getFullYear() - birth.getFullYear();
  const m = now.getMonth() - birth.getMonth();
  if (m < 0 || (m === 0 && now.getDate() < birth.getDate())) age -= 1;
  return age;
}

const ACTION_LABELS = {
  VERIFYING: 'Tiếp nhận & đang xác minh tình trạng người cao tuổi',
  CALLED_FAMILY: 'Đã liên hệ người thân khẩn cấp',
  DISPATCHED_115: 'Đã điều phối cấp cứu 115',
  FALSE_ALARM: 'Đánh dấu báo động giả (False Alarm)',
};

/** Ánh xạ EmergencyAlertResponse từ Spring Boot sang định dạng hiển thị của Web. */
export function mapBackendAlert(dto) {
  const sourceType = mapBackendSource(dto.triggerSource);
  const createdAt = dto.createdAt || new Date().toISOString();
  const lastTriggeredAt = dto.lastTriggeredAt || createdAt;
  return {
    id: dto.id,
    elderlyId: dto.elderId,
    elderFullName: dto.elderFullName || null,
    sourceType,
    severity: dto.severity || 'CRITICAL',
    status: mapBackendStatus(dto.alertStatus, dto.latestActionTaken),
    occurrenceCount: dto.occurrenceCount || 1,
    assignedStaffId: dto.assignedStaffId || null,
    assignedStaffName: dto.assignedStaffName || null,
    acknowledgedBy: dto.acknowledgedByStaffName || null,
    acknowledgedById: dto.acknowledgedByStaffId || null,
    acknowledgedAt: dto.acknowledgedByStaffId ? lastTriggeredAt : null,
    createdAt,
    lastTriggeredAt,
    isSimulated: Boolean(dto.isSimulated),
    title: dto.description || `Cảnh báo ${sourceType} — ${dto.elderFullName || ''}`.trim(),
    description: dto.description || `Phát hiện tín hiệu ${sourceType} từ hệ thống giám sát CareNest.`,
    vitalsSnapshot: null,
    cameraInfo: null,
    elderDetail: null,
    timeline: [
      {
        at: createdAt,
        actor: dto.isSimulated ? 'Bộ giả lập [SIMULATED]' : 'Hệ thống CareNest',
        text: dto.description || `Phát sinh cảnh báo ${sourceType}.`,
      },
    ],
  };
}

/** Ánh xạ EmergencyAlertDetailResponse từ GET /api/v1/emergency-alerts/{id} kèm sinh tồn, camera và lịch sử xử lý thật. */
export function mapBackendAlertDetail(dto) {
  const sourceType = mapBackendSource(dto.triggerSource);
  const createdAt = dto.createdAt || new Date().toISOString();
  const lastTriggeredAt = dto.lastTriggeredAt || createdAt;
  const history = Array.isArray(dto.solvingHistory) ? dto.solvingHistory : [];
  const latestAction = history[0]?.actionTaken || null;

  const elderDto = dto.elder || null;
  const fullName = elderDto?.fullName || 'Người cao tuổi';
  const nameParts = fullName.trim().split(/\s+/);
  const elderDetail = elderDto
    ? {
        id: elderDto.id,
        name: fullName,
        letter: (nameParts[nameParts.length - 1] || fullName).charAt(0).toUpperCase(),
        tone: 'teal',
        age: calcAge(elderDto.dateOfBirth),
        address: elderDto.homeAddress || 'Chưa cập nhật địa chỉ',
        relative: elderDto.familyMemberName || 'Người thân',
        relation: 'Người thân khẩn cấp',
        phone: elderDto.familyMemberPhone || elderDto.localEmergencyPhone || '115',
        localEmergencyPhone: elderDto.localEmergencyPhone || '115',
        cam: dto.camera?.serialNumber || 'Chưa gán Camera',
        room: dto.camera?.roomName || 'Chưa rõ vị trí',
        medicalHistory: elderDto.medicalHistoryNotes || 'Chưa có ghi chú tiền sử y tế.',
      }
    : null;

  const cameraInfo = dto.camera
    ? {
        id: dto.camera.id,
        camId: dto.camera.serialNumber || 'CAM-AI',
        room: dto.camera.roomName || 'Phòng khách',
        status: dto.camera.status || 'ONLINE',
        confidence: sourceType === 'CAMERA_STROKE' ? 93 : null,
      }
    : null;

  const vitalsSnapshot = dto.latestVitals
    ? {
        smartwatchId: dto.latestVitals.smartwatchId || null,
        bpm: dto.latestVitals.heartRate ?? '--',
        spo2: dto.latestVitals.spo2 ?? '--',
        battery: dto.latestVitals.batteryPercent ?? '--',
        watchOnline: dto.latestVitals.isConnected ?? true,
        isViolated: Boolean(dto.latestVitals.isViolated),
        measuredAt: dto.latestVitals.measuredAt || lastTriggeredAt,
      }
    : null;

  const solvingEvents = [...history].reverse().map((ps) => {
    const baseText = ACTION_LABELS[ps.actionTaken] || `Cập nhật xử lý (${ps.actionTaken || ps.solvingStatus})`;
    const extras = [];
    if (ps.familyContacted) extras.push('đã gọi người thân');
    if (ps.emergencyDispatched) extras.push('đã điều phối 115');
    const suffix = extras.length ? ` [${extras.join(', ')}]` : '';
    const notePart = ps.resolutionNote ? `: ${ps.resolutionNote}` : '.';
    return {
      at: ps.solvedAt || lastTriggeredAt,
      actor: ps.staffName || dto.acknowledgedByStaffName || 'Nhân viên trực',
      text: `${baseText}${suffix}${notePart}`,
    };
  });

  const timeline = [
    {
      at: createdAt,
      actor: dto.isSimulated ? 'Bộ giả lập [SIMULATED]' : 'Hệ thống CareNest',
      text: dto.description || `Phát sinh cảnh báo ${sourceType}.`,
    },
    ...solvingEvents,
  ];

  return {
    id: dto.id,
    elderlyId: elderDto?.id || null,
    elderFullName: elderDto?.fullName || null,
    sourceType,
    severity: dto.severity || 'CRITICAL',
    status: mapBackendStatus(dto.alertStatus, latestAction),
    occurrenceCount: dto.occurrenceCount || 1,
    assignedStaffId: dto.assignedStaffId || null,
    assignedStaffName: dto.assignedStaffName || null,
    acknowledgedBy: dto.acknowledgedByStaffName || null,
    acknowledgedById: dto.acknowledgedByStaffId || null,
    acknowledgedAt: history[history.length - 1]?.solvedAt || (dto.acknowledgedByStaffId ? lastTriggeredAt : null),
    createdAt,
    lastTriggeredAt,
    isSimulated: Boolean(dto.isSimulated),
    title: dto.description || `Cảnh báo ${sourceType} — ${elderDto?.fullName || ''}`.trim(),
    description: dto.description || `Phát hiện tín hiệu ${sourceType} từ hệ thống giám sát CareNest.`,
    vitalsSnapshot,
    cameraInfo,
    elderDetail,
    timeline,
  };
}

/**
 * Đăng ký nhận cảnh báo thời gian thực:
 * - Khi nối Backend (USE_MOCK=false): mở luồng SSE qua fetch + Bearer JWT (không đưa token lên URL)
 *   và phân tích đầy đủ các sự kiện có tên (connected, alert.created, alert.deduplicated, alert.acknowledged, alert.resolved).
 * - Khi chạy chế độ Mock: dùng Event Bus nội bộ.
 */
export function subscribeLiveAlerts(listener, onStatusChange = null) {
  if (!USE_MOCK) {
    const token = getAuthToken();
    if (!token) {
      onStatusChange?.(false);
      return () => {};
    }

    let closed = false;
    let controller = null;
    let retryTimer = null;

    const dispatchBlock = (block) => {
      const lines = block.split(/\r?\n/);
      let eventName = 'message';
      const dataLines = [];
      for (const line of lines) {
        if (!line || line.startsWith(':')) continue;
        if (line.startsWith('event:')) {
          eventName = line.slice(6).trim();
        } else if (line.startsWith('data:')) {
          dataLines.push(line.slice(5).trim());
        }
      }
      if (!dataLines.length) return;
      try {
        const parsed = JSON.parse(dataLines.join('\n'));
        if (eventName === 'connected') {
          onStatusChange?.(true);
          return;
        }
        if (parsed?.alert) {
          listener({ ...parsed, type: eventName || parsed.type, alert: mapBackendAlert(parsed.alert) });
        }
      } catch {
        // bỏ qua gói JSON không hợp lệ
      }
    };

    const connect = async () => {
      if (closed) return;
      controller = new AbortController();
      try {
        const res = await fetch(`${API_BASE_URL}/emergency-alerts/stream`, {
          method: 'GET',
          headers: {
            Authorization: `Bearer ${token}`,
            Accept: 'text/event-stream',
            'Cache-Control': 'no-cache',
          },
          signal: controller.signal,
        });

        if (res.status === 401 || res.status === 403 || !res.ok || !res.body) {
          onStatusChange?.(false);
          if (res.status !== 401 && res.status !== 403 && !closed) {
            retryTimer = setTimeout(connect, 3000);
          }
          return;
        }

        onStatusChange?.(true);
        const reader = res.body.getReader();
        const decoder = new TextDecoder('utf-8');
        let buffer = '';

        while (!closed) {
          const { value, done } = await reader.read();
          if (done) break;
          buffer += decoder.decode(value, { stream: true });
          const parts = buffer.split(/\r?\n\r?\n/);
          buffer = parts.pop() || '';
          for (const block of parts) {
            if (block.trim()) dispatchBlock(block);
          }
        }

        onStatusChange?.(false);
        if (!closed) {
          retryTimer = setTimeout(connect, 3000);
        }
      } catch {
        onStatusChange?.(false);
        if (!closed) {
          retryTimer = setTimeout(connect, 3000);
        }
      }
    };

    connect();

    return () => {
      closed = true;
      clearTimeout(retryTimer);
      controller?.abort();
    };
  }

  onStatusChange?.(true);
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

export async function listAlerts(currentAlerts = []) {
  if (!USE_MOCK) {
    const page = await apiRequest('/emergency-alerts?page=0&size=100');
    return sortAlertsByPriority((page?.items || []).map(mapBackendAlert));
  }
  return sortAlertsByPriority(currentAlerts);
}

export async function getAlertById(id, currentAlerts = []) {
  if (!USE_MOCK) {
    const dto = await apiRequest(`/emergency-alerts/${id}`);
    return mapBackendAlertDetail(dto);
  }
  const found = currentAlerts.find((a) => a.id === id);
  if (!found) throw new ApiError(404, 'Không tìm thấy cảnh báo này.');
  return found;
}

/**
 * Tiếp nhận xử lý và khóa cảnh báo (Acknowledge) cho Staff hiện tại;
 * ném lỗi 409 nếu cảnh báo đã bị Staff khác tiếp nhận trước đó (chống double-claim).
 */
export async function acknowledgeAlert(id, staff, currentAlerts) {
  if (!USE_MOCK) {
    const dto = await apiRequest(`/emergency-alerts/${id}/acknowledge`, { method: 'PATCH' });
    return mapBackendAlert(dto);
  }

  const target = currentAlerts.find((a) => a.id === id);
  if (!target) throw new ApiError(404, 'Không tìm thấy cảnh báo.');
  if (!staff) throw new ApiError(403, 'Không xác định được nhân viên đang đăng nhập.');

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
  if (!['RESOLVED', 'FALSE_ALARM'].includes(nextStatus)) {
    throw new ApiError(400, 'Trạng thái đóng cảnh báo không hợp lệ.');
  }

  if (!USE_MOCK) {
    const dto = await apiRequest(`/emergency-alerts/${id}/resolve`, {
      method: 'PATCH',
      body: {
        actionTaken: nextStatus === 'FALSE_ALARM' ? 'FALSE_ALARM' : 'VERIFYING',
        resolutionNote: note,
      },
    });
    return mapBackendAlert(dto);
  }

  const target = currentAlerts.find((a) => a.id === id);
  if (!target) throw new ApiError(404, 'Không tìm thấy cảnh báo.');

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
  if (!USE_MOCK) {
    const mappedSource = sourceType === 'WATCH_VITAL' ? 'WATCH_VITAL_VIOLATION' : sourceType;
    const dto = await apiRequest('/emergency-alerts/sos', {
      method: 'POST',
      body: {
        elderId: elderlyId,
        triggerSource: mappedSource,
        isSimulated,
        description: note || null,
      },
    });
    return { alert: mapBackendAlert(dto), deduplicated: Boolean(dto.deduplicated) };
  }

  const elder = families.find((f) => f.id === elderlyId);
  if (!elder) throw new ApiError(404, 'Không tìm thấy hồ sơ người cao tuổi.');

  const nowMs = Date.now();
  const nowIso = new Date(nowMs).toISOString();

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
