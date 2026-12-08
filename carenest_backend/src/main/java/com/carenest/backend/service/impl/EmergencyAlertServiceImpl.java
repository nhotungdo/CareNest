package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.ResolveAlertRequest;
import com.carenest.backend.dto.request.SosTriggerRequest;
import com.carenest.backend.dto.response.EmergencyAlertDetailResponse;
import com.carenest.backend.dto.response.EmergencyAlertResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.ProblemSolvingResponse;
import com.carenest.backend.entity.Camera;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.EmergencyAlert;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.ProblemSolving;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.entity.VitalRecord;
import com.carenest.backend.enums.AlertSeverity;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.enums.ProblemSolvingAction;
import com.carenest.backend.enums.ProblemSolvingStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.CameraRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.EmergencyAlertRepository;
import com.carenest.backend.repository.ProblemSolvingRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.repository.VitalRecordRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.AlertStreamService;
import com.carenest.backend.service.EmergencyAlertService;
import com.carenest.backend.service.MonitoringShiftService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EmergencyAlertServiceImpl implements EmergencyAlertService {
    private static final long DEDUP_WINDOW_SECONDS = 120L;
    private static final Set<AlertTriggerSource> DEDUP_SOURCES =
            Set.of(AlertTriggerSource.WATCH_SOS, AlertTriggerSource.NO_RESPONSE);
    private static final List<AlertStatus> OPEN_STATUSES = List.of(AlertStatus.NEW, AlertStatus.PROCESSING);

    private final EmergencyAlertRepository repository;
    private final ElderRepository elders;
    private final StaffRepository staffs;
    private final CameraRepository cameras;
    private final SmartwatchRepository smartwatches;
    private final VitalRecordRepository vitalRecords;
    private final ProblemSolvingRepository problemSolvings;
    private final UserDataAccess access;
    private final MonitoringShiftService shiftService;
    private final AlertStreamService streamService;

    /**
     * Lấy danh sách cảnh báo khẩn cấp theo phạm vi phân quyền:
     * Family Member bắt buộc truyền elderId thuộc quyền sở hữu; Staff/Manager xem toàn bộ hàng đợi hoặc lọc theo tiêu chí.
     */
    @Override
    public PageResponse<EmergencyAlertResponse> list(
            CustomUserDetails actor,
            String elderId,
            AlertStatus status,
            AlertTriggerSource triggerSource,
            int page,
            int size) {
        var pageRequest = ApiPage.of(page, size);

        if (elderId != null) {
            access.requireElderAccess(actor, elderId);
            Page<EmergencyAlert> alerts = status == null
                    ? repository.findByElder_IdOrderByCreatedAtDesc(elderId, pageRequest)
                    : repository.findByElder_IdAndAlertStatusOrderByCreatedAtDesc(elderId, status, pageRequest);
            return PageResponse.from(alerts.map(a -> toResponse(a, false)));
        }

        if (actor.role() == UserRole.FAMILY_MEMBER) {
            throw new BadRequestException("elderId is required");
        }
        if (actor.role() != UserRole.STAFF && actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }

        Page<EmergencyAlert> alerts;
        if (status != null && triggerSource != null) {
            alerts = repository.findByAlertStatusAndTriggerSourceOrderByLastTriggeredAtDesc(status, triggerSource, pageRequest);
        } else if (status != null) {
            alerts = repository.findByAlertStatusOrderByLastTriggeredAtDesc(status, pageRequest);
        } else if (triggerSource != null) {
            alerts = repository.findByTriggerSourceOrderByLastTriggeredAtDesc(triggerSource, pageRequest);
        } else {
            alerts = repository.findAllByOrderByLastTriggeredAtDesc(pageRequest);
        }
        return PageResponse.from(alerts.map(a -> toResponse(a, false)));
    }

    /**
     * Xem chi tiết một cảnh báo: tổng hợp thông tin người cao tuổi, SĐT người thân, thiết bị Camera (ẩn RTSP bí mật),
     * chỉ số sinh tồn Đồng hồ AI mới nhất và lịch sử xử lý ProblemSolving.
     */
    @Override
    public EmergencyAlertDetailResponse getDetail(CustomUserDetails actor, String id) {
        EmergencyAlert alert = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
        Elder elder = alert.getElder();
        if (actor.role() == UserRole.FAMILY_MEMBER) {
            access.requireElderAccess(actor, elder.getId());
        } else if (actor.role() != UserRole.STAFF && actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }

        List<ProblemSolving> history = problemSolvings.findByAlert_IdOrderBySolvedAtDesc(alert.getId());
        ProblemSolving latestLock = history.isEmpty() ? null : history.getFirst();

        FamilyMember family = elder.getFamilyMember();
        var elderSummary = new EmergencyAlertDetailResponse.ElderSummary(
                elder.getId(),
                elder.getFullName(),
                elder.getDateOfBirth(),
                elder.getHomeAddress(),
                elder.getMedicalHistoryNotes(),
                elder.getLocalEmergencyPhone(),
                family == null ? null : family.getFullName(),
                family == null ? null : family.getPhone());

        Camera cam = alert.getCamera() != null
                ? alert.getCamera()
                : cameras.findFirstByElder_Id(elder.getId()).orElse(null);
        var cameraSummary = cam == null ? null : new EmergencyAlertDetailResponse.CameraSummary(
                cam.getId(),
                cam.getSerialNumber(),
                cam.getRoomName(),
                cam.getStatus() == null ? null : cam.getStatus().name());

        Smartwatch watch = alert.getSmartwatch() != null
                ? alert.getSmartwatch()
                : smartwatches.findByElder_Id(elder.getId()).orElse(null);
        VitalRecord vital = vitalRecords.findFirstByElder_IdOrderByMeasuredAtDesc(elder.getId()).orElse(null);
        var vitalSummary = (watch == null && vital == null) ? null : new EmergencyAlertDetailResponse.WatchVitalSummary(
                watch == null ? null : watch.getId(),
                watch == null ? null : watch.getBatteryPercent(),
                watch == null ? null : watch.getIsConnected(),
                vital == null ? null : vital.getHeartRate(),
                vital == null ? null : vital.getSpo2(),
                vital == null ? null : vital.getIsViolated(),
                vital == null ? null : vital.getMeasuredAt());

        List<ProblemSolvingResponse> solvingResponses = history.stream()
                .map(ps -> new ProblemSolvingResponse(
                        ps.getId(),
                        alert.getId(),
                        ps.getActionTaken(),
                        ps.getSolvingStatus(),
                        ps.getSolvedAt(),
                        ps.getStaff() == null ? null : ps.getStaff().getFullName(),
                        ps.getResolutionNote(),
                        ps.getFamilyContacted(),
                        ps.getEmergencyDispatched()))
                .toList();

        Staff assigned = alert.getAssignedStaff();
        Staff ackStaff = latestLock == null ? null : latestLock.getStaff();
        return new EmergencyAlertDetailResponse(
                alert.getId(),
                alert.getTriggerSource(),
                alert.getSeverity(),
                alert.getAlertStatus(),
                alert.getWatchVoiceAsked(),
                alert.getElderRespondedOnWatch(),
                alert.getOccurrenceCount(),
                alert.getCreatedAt(),
                alert.getLastTriggeredAt(),
                alert.getIsSimulated(),
                alert.getDescription(),
                assigned == null ? null : assigned.getId(),
                assigned == null ? null : assigned.getFullName(),
                ackStaff == null ? null : ackStaff.getId(),
                ackStaff == null ? null : ackStaff.getFullName(),
                elderSummary,
                cameraSummary,
                vitalSummary,
                solvingResponses);
    }

    /**
     * Kích hoạt cảnh báo SOS / Không phản hồi / Dữ liệu giả lập:
     * - Chống trùng lặp (Deduplication) trong cửa sổ 120 giây: gộp vào sự cố đang mở và tăng occurrenceCount.
     * - Tự động gắn Camera/Smartwatch, tự động định tuyến Staff trực ca và đẩy sự kiện qua kênh SSE realtime.
     */
    @Override
    @Transactional
    public EmergencyAlertResponse triggerSos(CustomUserDetails actor, SosTriggerRequest request) {
        if (actor.role() == UserRole.FAMILY_MEMBER) {
            access.requireElderAccess(actor, request.elderId());
        } else if (actor.role() != UserRole.STAFF && actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }

        Elder elder = elders.findById(request.elderId()).orElseThrow(ResourceNotFoundException::new);
        AlertTriggerSource source = request.triggerSource() == null
                ? AlertTriggerSource.WATCH_SOS : request.triggerSource();
        LocalDateTime now = LocalDateTime.now();

        // UC-15: Deduplicate repeated WATCH_SOS / NO_RESPONSE within 120 seconds for an open incident
        if (DEDUP_SOURCES.contains(source)) {
            Optional<EmergencyAlert> existing = repository
                    .findFirstByElder_IdAndTriggerSourceAndAlertStatusInAndLastTriggeredAtAfterOrderByLastTriggeredAtDesc(
                            elder.getId(), source, OPEN_STATUSES, now.minusSeconds(DEDUP_WINDOW_SECONDS));
            if (existing.isPresent()) {
                EmergencyAlert alert = existing.get();
                int count = alert.getOccurrenceCount() == null ? 1 : alert.getOccurrenceCount();
                alert.setOccurrenceCount(count + 1);
                alert.setLastTriggeredAt(now);
                EmergencyAlert saved = repository.save(alert);
                EmergencyAlertResponse response = toResponse(saved, true);
                streamService.broadcast("alert.deduplicated", response);
                return response;
            }
        }

        EmergencyAlert alert = new EmergencyAlert();
        alert.setElder(elder);
        alert.setTriggerSource(source);
        alert.setSeverity(resolveDefaultSeverity(source));
        alert.setAlertStatus(AlertStatus.NEW);
        alert.setWatchVoiceAsked(Boolean.TRUE.equals(request.watchVoiceAsked())
                || source == AlertTriggerSource.NO_RESPONSE);
        alert.setElderRespondedOnWatch(Boolean.TRUE.equals(request.elderRespondedOnWatch()));
        alert.setOccurrenceCount(1);
        alert.setLastTriggeredAt(now);
        alert.setIsSimulated(Boolean.TRUE.equals(request.isSimulated()));
        alert.setDescription(trimOrNull(request.description()));

        cameras.findFirstByElder_Id(elder.getId()).ifPresent(alert::setCamera);
        smartwatches.findByElder_Id(elder.getId()).ifPresent(alert::setSmartwatch);
        shiftService.findResponsibleStaffForElder(elder.getId()).ifPresent(alert::setAssignedStaff);

        EmergencyAlert saved = repository.save(alert);
        EmergencyAlertResponse response = toResponse(saved, false);
        streamService.broadcast("alert.created", response);
        return response;
    }

    /**
     * Nhân viên trực tiếp nhận xử lý cảnh báo (Acknowledge): chuyển trạng thái NEW → PROCESSING và tạo bản ghi
     * khóa trong bảng problem_solvings; từ chối (409) nếu đã có nhân viên khác tiếp nhận trước đó.
     */
    @Override
    @Transactional
    public EmergencyAlertResponse acknowledge(CustomUserDetails actor, String id) {
        if (actor.role() != UserRole.STAFF) {
            throw new ForbiddenException();
        }
        EmergencyAlert alert = repository.findById(id).orElseThrow(ResourceNotFoundException::new);

        if (alert.getAlertStatus() == AlertStatus.RESOLVED) {
            throw new ConflictException("Alert is already resolved");
        }

        Optional<ProblemSolving> existingLock = problemSolvings.findFirstByAlert_IdOrderBySolvedAtDesc(alert.getId());
        if (existingLock.isPresent()) {
            Staff owner = existingLock.get().getStaff();
            if (!owner.getId().equals(actor.id())) {
                throw new ConflictException("Alert already acknowledged by " + owner.getFullName());
            }
            return toResponse(alert, false, owner, existingLock.get().getActionTaken());
        }

        Staff staff = staffs.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
        alert.setAlertStatus(AlertStatus.PROCESSING);
        if (alert.getAssignedStaff() == null) {
            alert.setAssignedStaff(staff);
        }
        EmergencyAlert savedAlert = repository.save(alert);

        ProblemSolving lock = new ProblemSolving();
        lock.setAlert(savedAlert);
        lock.setStaff(staff);
        lock.setActionTaken(ProblemSolvingAction.VERIFYING);
        lock.setSolvingStatus(ProblemSolvingStatus.IN_PROGRESS);
        lock.setSolvedAt(LocalDateTime.now());
        problemSolvings.save(lock);

        EmergencyAlertResponse response = toResponse(savedAlert, false, staff, lock.getActionTaken());
        streamService.broadcast("alert.acknowledged", response);
        return response;
    }

    /**
     * Đóng sự cố (RESOLVED hoặc đánh dấu FALSE_ALARM): kiểm tra quyền khóa của Staff đang xử lý,
     * lưu hành động đã thực hiện cùng ghi chú vào problem_solvings và phát thông báo cập nhật qua SSE.
     */
    @Override
    @Transactional
    public EmergencyAlertResponse resolve(CustomUserDetails actor, String id, ResolveAlertRequest request) {
        if (actor.role() != UserRole.STAFF && actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }
        EmergencyAlert alert = repository.findById(id).orElseThrow(ResourceNotFoundException::new);

        if (alert.getAlertStatus() == AlertStatus.RESOLVED) {
            throw new ConflictException("Alert is already resolved");
        }

        Optional<ProblemSolving> existingLock = problemSolvings.findFirstByAlert_IdOrderBySolvedAtDesc(alert.getId());
        if (actor.role() == UserRole.STAFF && existingLock.isPresent()
                && !existingLock.get().getStaff().getId().equals(actor.id())) {
            throw new ConflictException("Alert is locked by " + existingLock.get().getStaff().getFullName());
        }

        alert.setAlertStatus(AlertStatus.RESOLVED);
        EmergencyAlert savedAlert = repository.save(alert);

        Staff resolverStaff = null;
        ProblemSolvingAction resolvedAction = request == null || request.actionTaken() == null
                ? ProblemSolvingAction.VERIFYING : request.actionTaken();
        if (existingLock.isPresent()) {
            ProblemSolving ps = existingLock.get();
            applyResolution(ps, request);
            problemSolvings.save(ps);
            resolverStaff = ps.getStaff();
            resolvedAction = ps.getActionTaken();
        } else if (actor.role() == UserRole.STAFF) {
            resolverStaff = staffs.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
            ProblemSolving ps = new ProblemSolving();
            ps.setAlert(savedAlert);
            ps.setStaff(resolverStaff);
            applyResolution(ps, request);
            problemSolvings.save(ps);
            resolvedAction = ps.getActionTaken();
        }

        EmergencyAlertResponse response = toResponse(savedAlert, false, resolverStaff, resolvedAction);
        streamService.broadcast("alert.resolved", response);
        return response;
    }

    /**
     * Ánh xạ thông tin kết quả xử lý (hành động, đã gọi gia đình/115, ghi chú) vào bản ghi ProblemSolving.
     */
    private void applyResolution(ProblemSolving ps, ResolveAlertRequest request) {
        ps.setActionTaken(request == null || request.actionTaken() == null
                ? ProblemSolvingAction.VERIFYING : request.actionTaken());
        if (request != null && request.familyContacted() != null) {
            ps.setFamilyContacted(request.familyContacted());
        }
        if (request != null && request.emergencyDispatched() != null) {
            ps.setEmergencyDispatched(request.emergencyDispatched());
        }
        if (request != null && request.resolutionNote() != null) {
            ps.setResolutionNote(trimOrNull(request.resolutionNote()));
        }
        ps.setSolvingStatus(ProblemSolvingStatus.RESOLVED);
        ps.setSolvedAt(LocalDateTime.now());
    }

    /**
     * Xác định mức độ nghiêm trọng mặc định dựa theo nguồn phát sinh cảnh báo.
     */
    private AlertSeverity resolveDefaultSeverity(AlertTriggerSource source) {
        return switch (source) {
            case CAMERA_STROKE, WATCH_SOS, NO_RESPONSE -> AlertSeverity.CRITICAL;
            case WATCH_VITAL_VIOLATION -> AlertSeverity.HIGH;
        };
    }

    private String trimOrNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private EmergencyAlertResponse toResponse(EmergencyAlert entity, boolean deduplicated) {
        ProblemSolving latest = problemSolvings.findFirstByAlert_IdOrderBySolvedAtDesc(entity.getId())
                .orElse(null);
        Staff ackStaff = latest == null ? null : latest.getStaff();
        ProblemSolvingAction latestAction = latest == null ? null : latest.getActionTaken();
        return toResponse(entity, deduplicated, ackStaff, latestAction);
    }

    private EmergencyAlertResponse toResponse(
            EmergencyAlert entity, boolean deduplicated, Staff ackStaff, ProblemSolvingAction latestAction) {
        Elder elder = entity.getElder();
        Staff assigned = entity.getAssignedStaff();
        return new EmergencyAlertResponse(
                entity.getId(),
                elder.getId(),
                entity.getTriggerSource(),
                entity.getAlertStatus(),
                entity.getCreatedAt(),
                entity.getSeverity(),
                assigned == null ? null : assigned.getId(),
                assigned == null ? null : assigned.getFullName(),
                ackStaff == null ? null : ackStaff.getId(),
                ackStaff == null ? null : ackStaff.getFullName(),
                entity.getOccurrenceCount(),
                entity.getLastTriggeredAt(),
                entity.getIsSimulated(),
                entity.getDescription(),
                elder.getFullName(),
                deduplicated,
                latestAction);
    }
}
