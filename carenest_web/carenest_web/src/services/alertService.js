import { ApiError, API_BASE_URL, apiRequest, getAuthToken } from './apiClient.js';

const SEVERITY_RANK = { CRITICAL: 4, HIGH: 3, MEDIUM: 2, LOW: 1 };

const STATUS_PRIORITY = {
  NEW: 5,
  ACKNOWLEDGED: 4,
  IN_PROGRESS: 3,
  DANGEROUS_RESOLVED: 2,
  RESOLVED: 1,
  FALSE_ALARM: 0,
};

export const DANGEROUS_ACTIONS = ['DISPATCH_AMBULANCE', 'FIRST_AID_GUIDE', 'DANGEROUS_CONFIRMED'];

export const DANGEROUS_OUTCOME_OPTIONS = [
  {
    value: 'DISPATCH_AMBULANCE',
    label: 'Nguy hiểm — Đã điều phối cấp cứu 115',
  },
  {
    value: 'FIRST_AID_GUIDE',
    label: 'Nguy hiểm — Đã hướng dẫn sơ cứu khẩn cấp tại chỗ',
  },
  {
    value: 'DANGEROUS_CONFIRMED',
    label: 'Nguy hiểm — Xác nhận khẩn cấp (gia đình đưa đi viện / can thiệp trực tiếp)',
  },
];

function mapBackendSource(src) {
  if (src === 'WATCH_VITAL_VIOLATION') return 'WATCH_VITAL';
  return src || 'WATCH_SOS';
}

function mapBackendStatus(st, latestAction = null) {
  if (st === 'PROCESSING') return 'ACKNOWLEDGED';
  if (st === 'RESOLVED' && latestAction === 'FALSE_ALARM') return 'FALSE_ALARM';
  if (st === 'RESOLVED' && DANGEROUS_ACTIONS.includes(latestAction)) return 'DANGEROUS_RESOLVED';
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
  SAFE_CONFIRMED: 'Kết luận an toàn — người cao tuổi ổn định',
  CALLED_FAMILY: 'Đã liên hệ người giám hộ khẩn cấp',
  DISPATCH_AMBULANCE: 'Nguy hiểm — Đã điều phối cấp cứu 115',
  FIRST_AID_GUIDE: 'Nguy hiểm — Hướng dẫn sơ cứu khẩn cấp tại chỗ',
  DANGEROUS_CONFIRMED: 'Kết luận trường hợp nguy hiểm / khẩn cấp',
  FALSE_ALARM: 'Đánh dấu báo động giả (False Alarm)',
};

export const FALSE_ALARM_REASONS = [
  { value: 'ACCIDENTAL_PRESS', label: 'Người cao tuổi bấm nhầm nút SOS' },
  { value: 'DEVICE_WEAR_ERROR', label: 'Đeo đồng hồ lỏng / sai vị trí đo' },
  { value: 'CAMERA_FALSE_DETECTION', label: 'Camera AI nhận diện nhầm tư thế' },
  { value: 'OTHER', label: 'Lý do khác (ghi rõ trong ghi chú)' },
];

export const VERIFICATION_STATUS_META = {
  PENDING: { label: 'Đang chờ phản hồi từ đồng hồ...', tone: 'orange', icon: 'hourglass_top' },
  REPLIED_SAFE: { label: 'Người cao tuổi xác nhận: TÔI ỔN', tone: 'green', icon: 'check_circle' },
  REPLIED_NEED_HELP: { label: 'Người cao tuổi xác nhận: CẦN GIÚP!', tone: 'red', icon: 'emergency' },
  NO_REPLY: { label: 'Không nhận được phản hồi từ đồng hồ', tone: 'purple', icon: 'phone_missed' },
};

/** Ánh xạ EmergencyAlertResponse từ Spring Boot (MySQL) sang định dạng hiển thị của Web. */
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
    latestActionTaken: dto.latestActionTaken || null,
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
        actor: 'Hệ thống CareNest',
        text: dto.description || `Phát sinh cảnh báo ${sourceType}.`,
      },
    ],
  };
}

/** Ánh xạ EmergencyAlertDetailResponse từ GET /api/v1/emergency-alerts/{id} kèm dữ liệu thật trong MySQL. */
export function mapBackendAlertDetail(dto) {
  const sourceType = mapBackendSource(dto.triggerSource);
  const createdAt = dto.createdAt || new Date().toISOString();
  const lastTriggeredAt = dto.lastTriggeredAt || createdAt;
  const history = Array.isArray(dto.solvingHistory) ? dto.solvingHistory : [];
  const latestAction = dto.latestActionTaken || history[0]?.actionTaken || null;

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
        relative: elderDto.familyMemberName || 'Người giám hộ',
        relation: 'Người giám hộ khẩn cấp',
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
        camId: dto.camera.serialNumber || 'Chưa gán Camera',
        room: dto.camera.roomName || 'Chưa rõ vị trí',
        status: dto.camera.status || 'ONLINE',
      }
    : null;

  const vitalsSnapshot = dto.latestVitals
    ? {
        smartwatchId: dto.latestVitals.smartwatchId || null,
        bpm: dto.latestVitals.heartRate ?? '--',
        spo2: dto.latestVitals.spo2 ?? '--',
        battery: dto.latestVitals.batteryPercent ?? '--',
        watchOnline: dto.latestVitals.isConnected ?? false,
        isViolated: Boolean(dto.latestVitals.isViolated),
        measuredAt: dto.latestVitals.measuredAt || lastTriggeredAt,
      }
    : null;

  const solvingEvents = [...history].reverse().map((ps) => {
    const baseText = ACTION_LABELS[ps.actionTaken] || `Cập nhật xử lý (${ps.actionTaken || ps.solvingStatus})`;
    const extras = [];
    if (ps.verificationStatus) {
      const vLabel = VERIFICATION_STATUS_META[ps.verificationStatus]?.label || ps.verificationStatus;
      extras.push(vLabel);
    }
    if (ps.familyContacted) extras.push('đã thông báo người giám hộ');
    if (ps.emergencyDispatched) extras.push('đã điều phối 115');
    if (ps.falseAlarmReason) {
      const rObj = FALSE_ALARM_REASONS.find((r) => r.value === ps.falseAlarmReason);
      extras.push(`lý do: ${rObj ? rObj.label : ps.falseAlarmReason}`);
    }
    if (ps.remeasureRequested) extras.push('yêu cầu đo lại thiết bị');
    const suffix = extras.length ? ` [${extras.join(' · ')}]` : '';
    const notePart = ps.resolutionNote ? `: ${ps.resolutionNote}` : '.';
    return {
      at: ps.solvedAt || lastTriggeredAt,
      actor: ps.staffName || dto.acknowledgedByStaffName || 'Nhân viên trực',
      text: `${baseText}${suffix}${notePart}`,
    };
  });

  const dispatchLogs = Array.isArray(dto.dispatchLogs) ? dto.dispatchLogs : [];
  const dispatchEvents = [...dispatchLogs].reverse().map((log) => ({
    at: log.dispatchedAt || lastTriggeredAt,
    actor: log.staffName || 'Nhân viên trực',
    text: `Điều phối khẩn cấp ${log.dispatchHotline || '115'} (${log.dispatchUnit || 'Trung tâm 115'}) tới ${log.elderAddressSnapshot || 'địa chỉ người cao tuổi'}${log.guardianNotified ? ` · Đã báo người giám hộ (${log.guardianPhone || ''})` : ''}${log.symptomsNote ? ` — ${log.symptomsNote}` : '.'}`,
  }));

  const timeline = [
    {
      at: createdAt,
      actor: 'Hệ thống CareNest',
      text: dto.description || `Phát sinh cảnh báo ${sourceType}.`,
    },
    ...dispatchEvents,
    ...solvingEvents,
  ];

  return {
    id: dto.id,
    elderlyId: elderDto?.id || null,
    elderFullName: elderDto?.fullName || null,
    sourceType,
    severity: dto.severity || 'CRITICAL',
    status: mapBackendStatus(dto.alertStatus, latestAction),
    latestActionTaken: latestAction,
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
    activeVerification: dto.activeVerification || null,
    dispatchLogs,
    latestSolving: history[0] || null,
    timeline,
  };
}

/**
 * Mở luồng Server-Sent Events (SSE) trực tiếp tới Spring Boot (/api/v1/emergency-alerts/stream) kèm Bearer JWT.
 */
export function subscribeLiveAlerts(listener, onStatusChange = null) {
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
        listener({
          ...parsed,
          type: eventName || parsed.type,
          alert: mapBackendAlert(parsed.alert),
          detail: parsed.detail || null,
        });
      } else if (parsed?.payload) {
        listener({
          ...parsed,
          type: eventName || parsed.type,
          payload: parsed.payload,
        });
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

export function sortAlertsByPriority(list = []) {
  return [...list].sort((a, b) => {
    const statusDiff = (STATUS_PRIORITY[b.status] ?? 0) - (STATUS_PRIORITY[a.status] ?? 0);
    if (statusDiff !== 0) return statusDiff;
    const sevDiff = (SEVERITY_RANK[b.severity] ?? 0) - (SEVERITY_RANK[a.severity] ?? 0);
    if (sevDiff !== 0) return sevDiff;
    return new Date(b.lastTriggeredAt).getTime() - new Date(a.lastTriggeredAt).getTime();
  });
}

/** Lấy danh sách cảnh báo khẩn cấp trực tiếp từ MySQL (GET /api/v1/emergency-alerts). */
export async function listAlerts() {
  const page = await apiRequest('/emergency-alerts?page=0&size=100');
  return sortAlertsByPriority((page?.items || []).map(mapBackendAlert));
}

/** Lấy chi tiết cảnh báo trực tiếp từ MySQL (GET /api/v1/emergency-alerts/{id}). */
export async function getAlertById(id) {
  const dto = await apiRequest(`/emergency-alerts/${id}`);
  return mapBackendAlertDetail(dto);
}

/** Tiếp nhận & khóa cảnh báo trực tiếp trong MySQL (PATCH /api/v1/emergency-alerts/{id}/acknowledge). */
export async function acknowledgeAlert(id) {
  const dto = await apiRequest(`/emergency-alerts/${id}/acknowledge`, { method: 'PATCH' });
  return mapBackendAlert(dto);
}

/** Gửi câu hỏi xác minh 1 lần tới đồng hồ người cao tuổi (POST /api/v1/emergency-alerts/{id}/verify-voice). */
export async function sendVoiceVerification(alertId, { templateId = null, questions = null } = {}) {
  return apiRequest(`/emergency-alerts/${alertId}/verify-voice`, {
    method: 'POST',
    body: { templateId, questions },
  });
}

/** Ghi nhận phản hồi xác minh (POST /api/v1/emergency-alerts/{id}/verify-reply). */
export async function replyVoiceVerification(alertId, { outcome, replyText = null }) {
  return apiRequest(`/emergency-alerts/${alertId}/verify-reply`, {
    method: 'POST',
    body: { outcome, replyText },
  });
}

/** Ghi nhận điều phối cấp cứu 115 & thông báo người giám hộ (POST /api/v1/emergency-alerts/{id}/dispatch). */
export async function dispatchEmergency(
  alertId,
  { dispatchHotline = '115', dispatchUnit = 'Trung tâm Cấp cứu 115', symptomsNote = '', guardianNotified = true } = {}
) {
  return apiRequest(`/emergency-alerts/${alertId}/dispatch`, {
    method: 'POST',
    body: {
      dispatchHotline,
      dispatchUnit,
      symptomsNote: symptomsNote || null,
      guardianNotified: Boolean(guardianNotified),
    },
  });
}

/** Đóng cảnh báo (An toàn, Trường hợp nguy hiểm, hoặc Báo động giả) trực tiếp trong MySQL (PATCH /api/v1/emergency-alerts/{id}/resolve). */
export async function resolveAlert(id, nextStatus, note, options = {}) {
  if (!['RESOLVED', 'DANGEROUS_RESOLVED', 'FALSE_ALARM'].includes(nextStatus)) {
    throw new ApiError(400, 'Trạng thái đóng cảnh báo không hợp lệ.');
  }

  const falseAlarmReason = options.falseAlarmReason || null;
  const remeasureRequested = Boolean(options.remeasureRequested);
  if (nextStatus === 'FALSE_ALARM' && !falseAlarmReason && !String(note || '').trim()) {
    throw new ApiError(400, 'Vui lòng chọn lý do báo động giả hoặc nhập ghi chú chi tiết.');
  }

  const resolvedAction =
    nextStatus === 'FALSE_ALARM'
      ? 'FALSE_ALARM'
      : nextStatus === 'DANGEROUS_RESOLVED'
        ? (DANGEROUS_ACTIONS.includes(options.actionTaken) ? options.actionTaken : 'DANGEROUS_CONFIRMED')
        : (options.actionTaken || 'SAFE_CONFIRMED');

  if (
    nextStatus === 'DANGEROUS_RESOLVED' &&
    resolvedAction !== 'DISPATCH_AMBULANCE' &&
    !String(note || '').trim()
  ) {
    throw new ApiError(400, 'Vui lòng nhập ghi chú xử lý chi tiết khi kết luận Trường hợp nguy hiểm.');
  }

  const dto = await apiRequest(`/emergency-alerts/${id}/resolve`, {
    method: 'PATCH',
    body: {
      actionTaken: resolvedAction,
      familyContacted: options.familyContacted ?? null,
      emergencyDispatched:
        resolvedAction === 'DISPATCH_AMBULANCE'
          ? true
          : (options.emergencyDispatched ?? null),
      resolutionNote: note || null,
      falseAlarmReason,
      remeasureRequested,
    },
  });
  return mapBackendAlert(dto);
}

/** Kích hoạt cảnh báo trực tiếp vào MySQL (POST /api/v1/emergency-alerts/sos). */
export async function triggerEmergencyEvent({ elderlyId, sourceType = 'WATCH_SOS', isSimulated = false, note = '' }) {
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
  if (diffHr < 24) return `${diffHr} giờ trước`;
  const diffDays = Math.floor(diffHr / 24);
  return `${diffDays} ngày trước`;
}
