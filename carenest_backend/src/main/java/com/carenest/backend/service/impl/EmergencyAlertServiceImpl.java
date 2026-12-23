package com.carenest.backend.service.impl;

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
import com.carenest.backend.dto.response.ProblemSolvingResponse;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.EmergencyAlert;
import com.carenest.backend.entity.EmergencyDispatchLog;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.ProblemSolving;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.entity.SystemConfig;
import com.carenest.backend.entity.VerificationQuestionTemplate;
import com.carenest.backend.entity.VitalRecord;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.AlertSeverity;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.enums.DispatchStatus;
import com.carenest.backend.enums.ProblemSolvingAction;
import com.carenest.backend.enums.ProblemSolvingStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.enums.VerificationStatus;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.EmergencyAlertRepository;
import com.carenest.backend.repository.EmergencyDispatchLogRepository;
import com.carenest.backend.repository.ProblemSolvingRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.repository.SystemConfigRepository;
import com.carenest.backend.repository.VerificationQuestionTemplateRepository;
import com.carenest.backend.repository.VitalRecordRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.AlertStreamService;
import com.carenest.backend.service.EmergencyAlertService;
import com.carenest.backend.service.MonitoringShiftService;
import com.carenest.backend.service.StaffAttendanceService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EmergencyAlertServiceImpl implements EmergencyAlertService {
    private static final long DEDUP_WINDOW_SECONDS = 120L;
    private static final Set<AlertTriggerSource> DEDUP_SOURCES =
            Set.of(AlertTriggerSource.WATCH_SOS, AlertTriggerSource.NO_RESPONSE, AlertTriggerSource.CAMERA_STROKE);
    private static final List<AlertStatus> OPEN_STATUSES = List.of(AlertStatus.NEW, AlertStatus.PROCESSING);

    private final EmergencyAlertRepository repository;
    private final ElderRepository elders;
    private final StaffRepository staffs;
    private final SmartwatchRepository smartwatches;
    private final VitalRecordRepository vitalRecords;
    private final ProblemSolvingRepository problemSolvings;
    private final VerificationQuestionTemplateRepository verificationTemplates;
    private final EmergencyDispatchLogRepository dispatchLogs;
    private final UserDataAccess access;
    private final MonitoringShiftService shiftService;
    private final AlertStreamService streamService;
    private final ObjectMapper mapper;

    @Autowired(required = false)
    private SystemConfigRepository systemConfigs;

    @Autowired(required = false)
    private StaffAttendanceService staffAttendanceService;

    private void requireShiftForElder(CustomUserDetails actor, String elderId) {
        if (staffAttendanceService != null) {
            staffAttendanceService.requireActiveShiftForElder(actor, elderId);
        }
    }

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
            if (actor.role() == UserRole.STAFF) {
                requireShiftForElder(actor, elderId);
            }
            Page<EmergencyAlert> alerts = status == null
                    ? repository.findByElder_IdOrderByCreatedAtDesc(elderId, pageRequest)
                    : repository.findByElder_IdAndAlertStatusOrderByCreatedAtDesc(elderId, status, pageRequest);
            return PageResponse.from(alerts.map(a -> toResponse(a, false)));
        }

        if (actor.role() == UserRole.FAMILY_MEMBER || actor.role() == UserRole.ELDER) {
            throw new BadRequestException("elderId is required");
        }
        if (actor.role() != UserRole.STAFF && actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }

        if (actor.role() == UserRole.STAFF && staffAttendanceService != null) {
            Set<String> allowedIds = staffAttendanceService.getActiveShiftElderIds(actor.id());
            if (allowedIds.isEmpty()) {
                return PageResponse.from(Page.empty(pageRequest));
            }
            Page<EmergencyAlert> alerts;
            if (status != null && triggerSource != null) {
                alerts = repository.findByElder_IdInAndAlertStatusAndTriggerSourceOrderByLastTriggeredAtDesc(
                        allowedIds, status, triggerSource, pageRequest);
            } else if (status != null) {
                alerts = repository.findByElder_IdInAndAlertStatusOrderByLastTriggeredAtDesc(
                        allowedIds, status, pageRequest);
            } else if (triggerSource != null) {
                alerts = repository.findByElder_IdInAndTriggerSourceOrderByLastTriggeredAtDesc(
                        allowedIds, triggerSource, pageRequest);
            } else {
                alerts = repository.findByElder_IdInOrderByLastTriggeredAtDesc(allowedIds, pageRequest);
            }
            return PageResponse.from(alerts.map(a -> toResponse(a, false)));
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
    /** Lấy chi tiết đầy đủ một sự cố (hồ sơ người cao tuổi, sinh tồn, xác minh 1 lần, log điều phối 115) cho Staff & Guardian. */
    @Override
    public EmergencyAlertDetailResponse getDetail(CustomUserDetails actor, String id) {
        EmergencyAlert alert = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
        Elder elder = alert.getElder();
        if (actor.role() == UserRole.FAMILY_MEMBER || actor.role() == UserRole.ELDER) {
            access.requireElderAccess(actor, elder.getId());
        } else if (actor.role() == UserRole.STAFF) {
            requireShiftForElder(actor, elder.getId());
        } else if (actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }

        List<ProblemSolving> history = problemSolvings.findByAlert_IdOrderBySolvedAtDesc(alert.getId());
        ProblemSolving latestLock = history.isEmpty() ? null : history.getFirst();

        FamilyMember family = elder.primaryGuardian();
        var elderSummary = new EmergencyAlertDetailResponse.ElderSummary(
                elder.getId(),
                elder.getFullName(),
                elder.getDateOfBirth(),
                elder.getHomeAddress(),
                elder.getMedicalHistoryNotes(),
                elder.getLocalEmergencyPhone(),
                family == null ? null : family.getFullName(),
                family == null ? null : family.getPhone());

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
                        ps.getEmergencyDispatched(),
                        readQuestions(ps.getConfirmQuestions()),
                        ps.getElderConfirmReply(),
                        ps.getVerificationStatus(),
                        ps.getVerificationSentAt(),
                        ps.getVerificationRepliedAt(),
                        ps.getFalseAlarmReason(),
                        ps.getRemeasureRequested()))
                .toList();

        PendingVerificationResponse activeVerification =
                (latestLock != null && latestLock.getVerificationStatus() != null)
                        ? toPendingVerification(latestLock)
                        : null;

        List<EmergencyDispatchLogResponse> dispatchLogResponses = dispatchLogs
                .findByAlert_IdOrderByDispatchedAtDesc(alert.getId())
                .stream()
                .map(this::toDispatchResponse)
                .toList();

        Staff assigned = alert.getAssignedStaff();
        Staff ackStaff = latestLock == null ? null : latestLock.getStaff();
        ProblemSolvingAction latestAction = latestLock == null ? null : latestLock.getActionTaken();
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
                null,
                vitalSummary,
                solvingResponses,
                activeVerification,
                dispatchLogResponses,
                latestAction);
    }

    /**
     * Kích hoạt cảnh báo SOS / Không phản hồi / Dữ liệu giả lập:
     * - Chống trùng lặp (Deduplication) trong cửa sổ 120 giây: gộp vào sự cố đang mở và tăng occurrenceCount.
     * - Tự động gắn Camera/Smartwatch, tự động định tuyến Staff trực ca và đẩy sự kiện qua kênh SSE realtime.
     */
    @Override
    @Transactional
    public EmergencyAlertResponse triggerSos(CustomUserDetails actor, SosTriggerRequest request) {
        if (actor.role() == UserRole.FAMILY_MEMBER || actor.role() == UserRole.ELDER) {
            access.requireElderAccess(actor, request.elderId());
        } else if (actor.role() != UserRole.STAFF && actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }

        Elder elder = elders.findById(request.elderId()).orElseThrow(ResourceNotFoundException::new);
        AlertTriggerSource source = request.triggerSource() == null
                ? AlertTriggerSource.WATCH_SOS : request.triggerSource();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime eventTime = request.triggeredAt() != null && !request.triggeredAt().isAfter(now.plusMinutes(5))
                ? request.triggeredAt()
                : now;

        String clientEventId = trimOrNull(request.clientEventId());
        if (clientEventId != null) {
            Optional<EmergencyAlert> replayed = findAlertByClientEventId(elder.getId(), clientEventId);
            if (replayed.isPresent()) {
                return toResponse(replayed.get(), true);
            }
        }

        // UC-15: Deduplicate repeated WATCH_SOS / NO_RESPONSE within 120 seconds for an open incident
        if (DEDUP_SOURCES.contains(source)) {
            Optional<EmergencyAlert> existing = repository
                    .findFirstByElder_IdAndTriggerSourceAndAlertStatusInAndLastTriggeredAtAfterOrderByLastTriggeredAtDesc(
                            elder.getId(), source, OPEN_STATUSES, eventTime.minusSeconds(DEDUP_WINDOW_SECONDS));
            if (existing.isPresent()) {
                EmergencyAlert alert = existing.get();
                int count = alert.getOccurrenceCount() == null ? 1 : alert.getOccurrenceCount();
                alert.setOccurrenceCount(count + 1);
                alert.setLastTriggeredAt(eventTime);
                EmergencyAlert saved = repository.save(alert);
                if (clientEventId != null) {
                    recordClientEventId(elder.getId(), clientEventId, saved.getId());
                }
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
        // Cờ elderRespondedOnWatch chỉ chuyển sang true sau khi người cao tuổi thực sự phản hồi xác minh (verify-reply).
        alert.setElderRespondedOnWatch(false);
        alert.setOccurrenceCount(1);
        alert.setLastTriggeredAt(eventTime);
        alert.setIsSimulated(Boolean.TRUE.equals(request.isSimulated()));
        alert.setDescription(trimOrNull(request.description()));

        smartwatches.findByElder_Id(elder.getId()).ifPresent(alert::setSmartwatch);
        shiftService.findResponsibleStaffForElder(elder.getId()).ifPresent(alert::setAssignedStaff);

        EmergencyAlert saved = repository.save(alert);
        if (clientEventId != null) {
            recordClientEventId(elder.getId(), clientEventId, saved.getId());
        }
        EmergencyAlertResponse response = toResponse(saved, false);
        streamService.broadcast("alert.created", response);
        return response;
    }

    private Optional<EmergencyAlert> findAlertByClientEventId(String elderId, String clientEventId) {
        if (systemConfigs == null) {
            return Optional.empty();
        }
        return systemConfigs.findByConfigGroupAndConfigKey("SOS_EVENT_DEDUP", elderId + ":" + clientEventId)
                .filter(c -> c.getPayloadJson() != null)
                .flatMap(c -> {
                    try {
                        String alertId = mapper.readTree(c.getPayloadJson()).path("alertId").asText(null);
                        return alertId == null ? Optional.empty() : repository.findById(alertId);
                    } catch (Exception ignored) {
                        return Optional.empty();
                    }
                });
    }

    private void recordClientEventId(String elderId, String clientEventId, String alertId) {
        if (systemConfigs == null) {
            return;
        }
        SystemConfig cfg = systemConfigs.findByConfigGroupAndConfigKey("SOS_EVENT_DEDUP", elderId + ":" + clientEventId)
                .orElseGet(SystemConfig::new);
        cfg.setConfigGroup("SOS_EVENT_DEDUP");
        cfg.setConfigKey(elderId + ":" + clientEventId);
        cfg.setIsActive(true);
        cfg.setPayloadJson(mapper.createObjectNode().put("alertId", alertId).toString());
        systemConfigs.save(cfg);
    }

    /**
     * Nhân viên trực tiếp nhận xử lý cảnh báo (Acknowledge): chuyển trạng thái NEW → PROCESSING và tạo bản ghi
     * khóa trong bảng problem_solvings; từ chối (409) nếu đã có nhân viên khác tiếp nhận trước đó.
     */
    /** Staff tiếp nhận xử lý cảnh báo (khóa quyền sở hữu chống 2 Staff tranh nhau) và bắn SSE cập nhật thời gian thực. */
    @Override
    @Transactional
    public EmergencyAlertResponse acknowledge(CustomUserDetails actor, String id) {
        if (actor.role() != UserRole.STAFF) {
            throw new ForbiddenException();
        }
        EmergencyAlert alert = loadAlertForUpdate(id);
        requireShiftForElder(actor, alert.getElder().getId());

        if (alert.getAlertStatus() == AlertStatus.RESOLVED) {
            throw new ConflictException("Alert is already resolved");
        }

        Staff staff = staffs.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
        if (staff.getAccountStatus() != null && staff.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new ForbiddenException();
        }

        Optional<ProblemSolving> existingLock = problemSolvings.findFirstByAlert_IdOrderBySolvedAtDesc(alert.getId());
        if (existingLock.isPresent()) {
            Staff owner = existingLock.get().getStaff();
            if (!owner.getId().equals(actor.id())) {
                throw new ConflictException("Cảnh báo đã được tiếp nhận bởi " + owner.getFullName());
            }
            if (alert.getAlertStatus() == AlertStatus.NEW) {
                alert.setAlertStatus(AlertStatus.PROCESSING);
                alert.setAssignedStaff(staff);
                alert = repository.save(alert);
            }
            return toResponse(alert, false, owner, existingLock.get().getActionTaken());
        }

        alert.setAlertStatus(AlertStatus.PROCESSING);
        alert.setAssignedStaff(staff);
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

    private EmergencyAlert loadAlertForUpdate(String id) {
        return repository.findByIdForUpdate(id)
                .or(() -> repository.findById(id))
                .orElseThrow(ResourceNotFoundException::new);
    }

    /**
     * Gửi câu hỏi xác minh 1 lần qua đồng hồ (Confirm 1x):
     * Tự động tiếp nhận khóa nếu chưa khóa, chặn trùng lặp (409) nếu đã gửi xác minh trước đó,
     * lưu bộ câu hỏi vào problem_solvings và phát sự kiện SSE alert.verification_sent.
     */
    /** Gửi mẫu câu hỏi xác minh 1 lần (UC-17) xuống đồng hồ Wear OS để phát TTS tiếng Việt. */
    @Override
    @Transactional
    public PendingVerificationResponse sendVoiceVerification(
            CustomUserDetails actor, String alertId, VoiceVerificationRequest request) {
        if (actor.role() != UserRole.STAFF) {
            throw new ForbiddenException();
        }
        EmergencyAlert alert = repository.findById(alertId).orElseThrow(ResourceNotFoundException::new);
        if (actor.role() == UserRole.STAFF) {
            requireShiftForElder(actor, alert.getElder().getId());
        }
        if (alert.getAlertStatus() == AlertStatus.RESOLVED) {
            throw new ConflictException("Alert is already resolved");
        }

        ProblemSolving ps = ensureStaffLock(actor, alert);
        if (ps.getVerificationStatus() != null) {
            throw new ConflictException("Voice verification has already been sent for this alert");
        }

        List<String> questions = resolveVerificationQuestions(alert, request);
        LocalDateTime now = LocalDateTime.now();
        ps.setConfirmQuestions(mapper.valueToTree(questions));
        ps.setVerificationStatus(VerificationStatus.PENDING);
        ps.setVerificationSentAt(now);
        ps.setActionTaken(ProblemSolvingAction.VERIFYING);
        ProblemSolving savedPs = problemSolvings.save(ps);

        alert.setWatchVoiceAsked(true);
        repository.save(alert);

        PendingVerificationResponse response = toPendingVerification(savedPs);
        streamService.broadcastEvent("alert.verification_sent",
                toResponse(alert, false, savedPs.getStaff(), savedPs.getActionTaken()), response);
        return response;
    }

    /**
     * Lấy yêu cầu xác minh đang chờ phản hồi (PENDING) của một người cao tuổi cho ứng dụng đồng hồ Wear OS / Mobile.
     */
    @Override
    public PendingVerificationResponse getPendingVerification(CustomUserDetails actor, String elderId) {
        if (elderId == null || elderId.isBlank()) {
            throw new BadRequestException("elderId is required");
        }
        if (actor.role() == UserRole.FAMILY_MEMBER || actor.role() == UserRole.ELDER) {
            access.requireElderAccess(actor, elderId);
        } else if (actor.role() != UserRole.STAFF && actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }

        Optional<ProblemSolving> pending = problemSolvings
                .findFirstByAlert_Elder_IdAndVerificationStatusOrderByVerificationSentAtDesc(
                        elderId, VerificationStatus.PENDING);
        if (pending.isEmpty() || pending.get().getAlert().getAlertStatus() == AlertStatus.RESOLVED) {
            return null;
        }
        return toPendingVerification(pending.get());
    }

    /**
     * Ghi nhận phản hồi xác minh từ đồng hồ (SAFE / NEED_HELP / NO_REPLY),
     * cập nhật trạng thái xác minh và phát sự kiện SSE alert.verified tức thời về màn hình Staff.
     */
    /** Ghi nhận phản hồi giọng nói từ đồng hồ người cao tuổi (hoặc trạng thái NO_REPLY) và bắn SSE về Web Staff. */
    @Override
    @Transactional
    public PendingVerificationResponse replyVoiceVerification(
            CustomUserDetails actor, String alertId, VoiceVerificationReplyRequest request) {
        EmergencyAlert alert = repository.findById(alertId).orElseThrow(ResourceNotFoundException::new);
        if (actor.role() == UserRole.FAMILY_MEMBER || actor.role() == UserRole.ELDER) {
            access.requireElderAccess(actor, alert.getElder().getId());
        } else if (actor.role() != UserRole.STAFF && actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }
        if (alert.getAlertStatus() == AlertStatus.RESOLVED) {
            throw new ConflictException("Alert is already resolved");
        }

        ProblemSolving ps = problemSolvings.findFirstByAlert_IdOrderBySolvedAtDesc(alert.getId()).orElse(null);
        if (ps == null || ps.getVerificationStatus() == null) {
            throw new ConflictException("No voice verification has been sent for this alert");
        }
        if (ps.getVerificationStatus() != VerificationStatus.PENDING) {
            throw new ConflictException("Voice verification has already been completed");
        }

        VerificationStatus status = parseVerificationOutcome(request == null ? null : request.outcome());
        String replyText = trimOrNull(request == null ? null : request.replyText());
        if (replyText == null) {
            replyText = switch (status) {
                case REPLIED_SAFE -> "Tôi ổn, không cần hỗ trợ";
                case REPLIED_NEED_HELP -> "Tôi cần hỗ trợ khẩn cấp";
                case NO_REPLY -> "Không có phản hồi từ đồng hồ";
                case PENDING -> null;
            };
        }

        ps.setVerificationStatus(status);
        ps.setElderConfirmReply(replyText);
        ps.setVerificationRepliedAt(LocalDateTime.now());
        ProblemSolving savedPs = problemSolvings.save(ps);

        alert.setElderRespondedOnWatch(status != VerificationStatus.NO_REPLY);
        repository.save(alert);

        PendingVerificationResponse response = toPendingVerification(savedPs);
        streamService.broadcastEvent("alert.verified",
                toResponse(alert, false, savedPs.getStaff(), savedPs.getActionTaken()), response);
        return response;
    }

    /**
     * Điều phối cấp cứu 115 & thông báo người giám hộ: ghi nhật ký vào emergency_dispatch_logs,
     * đánh dấu đã điều phối/liên hệ người giám hộ trong problem_solvings và phát SSE alert.dispatched.
     */
    /** Ghi nhận điều phối cấp cứu 115 (UC-18), lưu log vào emergency_dispatch_logs & kích hoạt cảnh báo tới Mobile Guardian. */
    @Override
    @Transactional
    public EmergencyDispatchLogResponse dispatchEmergency(
            CustomUserDetails actor, String alertId, DispatchEmergencyRequest request) {
        if (actor.role() != UserRole.STAFF) {
            throw new ForbiddenException();
        }
        EmergencyAlert alert = repository.findById(alertId).orElseThrow(ResourceNotFoundException::new);
        if (actor.role() == UserRole.STAFF) {
            requireShiftForElder(actor, alert.getElder().getId());
        }
        if (alert.getAlertStatus() == AlertStatus.RESOLVED) {
            throw new ConflictException("Alert is already resolved");
        }

        ProblemSolving ps = ensureStaffLock(actor, alert);
        Elder elder = alert.getElder();
        FamilyMember guardian = elder.primaryGuardian();

        String hotline = trimOrNull(request == null ? null : request.dispatchHotline());
        if (hotline == null) {
            hotline = trimOrNull(elder.getLocalEmergencyPhone());
        }
        if (hotline == null) {
            hotline = "115";
        }
        String unit = trimOrNull(request == null ? null : request.dispatchUnit());
        if (unit == null) {
            unit = "Trung tâm Cấp cứu 115";
        }
        String symptomsNote = trimOrNull(request == null ? null : request.symptomsNote());
        boolean notifyGuardian = request == null || request.guardianNotified() == null || request.guardianNotified();

        EmergencyDispatchLog log = new EmergencyDispatchLog();
        log.setAlert(alert);
        log.setProblemSolving(ps);
        log.setStaff(ps.getStaff());
        log.setDispatchHotline(hotline);
        log.setDispatchUnit(unit);
        log.setElderAddressSnapshot(elder.getHomeAddress());
        log.setSymptomsNote(symptomsNote);
        log.setGuardianName(guardian == null ? null : guardian.getFullName());
        log.setGuardianPhone(guardian == null ? null : guardian.getPhone());
        log.setGuardianNotified(notifyGuardian);
        log.setDispatchStatus(DispatchStatus.DISPATCHED);
        log.setDispatchedAt(LocalDateTime.now());
        EmergencyDispatchLog savedLog = dispatchLogs.save(log);

        ps.setEmergencyDispatched(true);
        if (notifyGuardian) {
            ps.setFamilyContacted(true);
        }
        ps.setActionTaken(ProblemSolvingAction.DISPATCH_AMBULANCE);
        problemSolvings.save(ps);

        EmergencyDispatchLogResponse response = toDispatchResponse(savedLog);
        streamService.broadcastEvent("alert.dispatched",
                toResponse(alert, false, ps.getStaff(), ps.getActionTaken()), response);
        return response;
    }

    /**
     * Đóng sự cố (RESOLVED hoặc đánh dấu FALSE_ALARM): kiểm tra quyền khóa của Staff đang xử lý,
     * bắt buộc lý do/ghi chú khi đánh dấu báo động giả, lưu vào problem_solvings và phát SSE.
     */
    /** Chốt kết luận và đóng cảnh báo (RESOLVED hoặc FALSE_ALARM — UC-19), bắn SSE rời khỏi hàng đợi đang mở. */
    @Override
    @Transactional
    public EmergencyAlertResponse resolve(CustomUserDetails actor, String id, ResolveAlertRequest request) {
        if (actor.role() != UserRole.STAFF && actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }
        EmergencyAlert alert = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
        if (actor.role() == UserRole.STAFF) {
            requireShiftForElder(actor, alert.getElder().getId());
        }

        if (alert.getAlertStatus() == AlertStatus.RESOLVED) {
            throw new ConflictException("Alert is already resolved");
        }

        Optional<ProblemSolving> existingLock = problemSolvings.findFirstByAlert_IdOrderBySolvedAtDesc(alert.getId());
        if (actor.role() == UserRole.STAFF && existingLock.isPresent()
                && !existingLock.get().getStaff().getId().equals(actor.id())) {
            throw new ConflictException("Alert is locked by " + existingLock.get().getStaff().getFullName());
        }

        ProblemSolvingAction resolvedAction = request == null || request.actionTaken() == null
                ? ProblemSolvingAction.VERIFYING : request.actionTaken();
        if (resolvedAction == ProblemSolvingAction.FALSE_ALARM) {
            String reason = trimOrNull(request == null ? null : request.falseAlarmReason());
            String note = trimOrNull(request == null ? null : request.resolutionNote());
            if (reason == null && note == null) {
                throw new BadRequestException("False alarm reason or resolution note is required");
            }
        } else if (resolvedAction == ProblemSolvingAction.DANGEROUS_CONFIRMED
                || resolvedAction == ProblemSolvingAction.FIRST_AID_GUIDE) {
            String note = trimOrNull(request == null ? null : request.resolutionNote());
            if (note == null) {
                throw new BadRequestException("Vui lòng nhập ghi chú chi tiết khi kết luận trường hợp nguy hiểm");
            }
        }

        alert.setAlertStatus(AlertStatus.RESOLVED);
        EmergencyAlert savedAlert = repository.save(alert);

        Staff resolverStaff = null;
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
     * Đảm bảo nhân viên hiện tại đang giữ khóa xử lý sự cố (tự động tiếp nhận nếu sự cố đang NEW).
     */
    private ProblemSolving ensureStaffLock(CustomUserDetails actor, EmergencyAlert alert) {
        Staff staff = staffs.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
        if (staff.getAccountStatus() != null && staff.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new ForbiddenException();
        }
        Optional<ProblemSolving> existingLock = problemSolvings.findFirstByAlert_IdOrderBySolvedAtDesc(alert.getId());
        if (existingLock.isPresent()) {
            Staff owner = existingLock.get().getStaff();
            if (!owner.getId().equals(actor.id())) {
                throw new ConflictException("Cảnh báo đang được khóa xử lý bởi " + owner.getFullName());
            }
            return existingLock.get();
        }
        alert.setAlertStatus(AlertStatus.PROCESSING);
        alert.setAssignedStaff(staff);
        EmergencyAlert savedAlert = repository.save(alert);

        ProblemSolving lock = new ProblemSolving();
        lock.setAlert(savedAlert);
        lock.setStaff(staff);
        lock.setActionTaken(ProblemSolvingAction.VERIFYING);
        lock.setSolvingStatus(ProblemSolvingStatus.IN_PROGRESS);
        lock.setSolvedAt(LocalDateTime.now());
        return problemSolvings.save(lock);
    }

    private List<String> resolveVerificationQuestions(EmergencyAlert alert, VoiceVerificationRequest request) {
        if (request != null && request.questions() != null) {
            List<String> custom = request.questions().stream()
                    .filter(q -> q != null && !q.isBlank())
                    .map(String::trim)
                    .toList();
            if (!custom.isEmpty()) {
                return custom;
            }
        }
        if (request != null && request.templateId() != null && !request.templateId().isBlank()) {
            VerificationQuestionTemplate template = verificationTemplates.findById(request.templateId())
                    .orElseThrow(ResourceNotFoundException::new);
            if (!Boolean.TRUE.equals(template.getIsActive())) {
                throw new BadRequestException("Verification template is inactive");
            }
            List<String> fromTemplate = readQuestions(template.getQuestionsJson());
            if (!fromTemplate.isEmpty()) {
                return fromTemplate;
            }
        }
        List<VerificationQuestionTemplate> defaults = verificationTemplates
                .findByTriggerSourceAndIsActiveTrueOrderBySortOrderAscCreatedAtAsc(alert.getTriggerSource().name());
        if (!defaults.isEmpty()) {
            List<String> fromDefault = readQuestions(defaults.getFirst().getQuestionsJson());
            if (!fromDefault.isEmpty()) {
                return fromDefault;
            }
        }
        throw new BadRequestException("At least one verification question or active template is required");
    }

    private VerificationStatus parseVerificationOutcome(String rawOutcome) {
        if (rawOutcome == null || rawOutcome.isBlank()) {
            throw new BadRequestException("outcome is required");
        }
        return switch (rawOutcome.trim().toUpperCase()) {
            case "SAFE", "REPLIED_SAFE" -> VerificationStatus.REPLIED_SAFE;
            case "NEED_HELP", "REPLIED_NEED_HELP" -> VerificationStatus.REPLIED_NEED_HELP;
            case "NO_REPLY" -> VerificationStatus.NO_REPLY;
            default -> throw new BadRequestException("outcome must be SAFE, NEED_HELP, or NO_REPLY");
        };
    }

    private List<String> readQuestions(JsonNode node) {
        List<String> list = new ArrayList<>();
        if (node != null && node.isArray()) {
            node.forEach(item -> {
                if (item != null && !item.asText().isBlank()) {
                    list.add(item.asText());
                }
            });
        }
        return list;
    }

    private PendingVerificationResponse toPendingVerification(ProblemSolving ps) {
        EmergencyAlert alert = ps.getAlert();
        Elder elder = alert.getElder();
        return new PendingVerificationResponse(
                alert.getId(),
                ps.getId(),
                elder.getId(),
                elder.getFullName(),
                alert.getTriggerSource(),
                ps.getStaff() == null ? null : ps.getStaff().getFullName(),
                readQuestions(ps.getConfirmQuestions()),
                ps.getVerificationStatus(),
                ps.getVerificationSentAt(),
                ps.getElderConfirmReply(),
                ps.getVerificationRepliedAt());
    }

    private EmergencyDispatchLogResponse toDispatchResponse(EmergencyDispatchLog log) {
        return new EmergencyDispatchLogResponse(
                log.getId(),
                log.getAlert().getId(),
                log.getStaff() == null ? null : log.getStaff().getId(),
                log.getStaff() == null ? null : log.getStaff().getFullName(),
                log.getDispatchHotline(),
                log.getDispatchUnit(),
                log.getElderAddressSnapshot(),
                log.getSymptomsNote(),
                log.getGuardianName(),
                log.getGuardianPhone(),
                log.getGuardianNotified(),
                log.getDispatchStatus(),
                log.getDispatchedAt());
    }

    /**
     * Ánh xạ thông tin kết quả xử lý (hành động, đã gọi gia đình/115, lý do báo động giả, đo lại thiết bị, ghi chú).
     */
    private void applyResolution(ProblemSolving ps, ResolveAlertRequest request) {
        ProblemSolvingAction nextAction = request == null || request.actionTaken() == null
                ? ProblemSolvingAction.VERIFYING : request.actionTaken();
        ps.setActionTaken(nextAction);
        if (request != null && request.familyContacted() != null) {
            ps.setFamilyContacted(Boolean.TRUE.equals(ps.getFamilyContacted()) || Boolean.TRUE.equals(request.familyContacted()));
        }
        if (nextAction == ProblemSolvingAction.DISPATCH_AMBULANCE) {
            ps.setEmergencyDispatched(true);
        } else if (request != null && request.emergencyDispatched() != null) {
            ps.setEmergencyDispatched(Boolean.TRUE.equals(ps.getEmergencyDispatched()) || Boolean.TRUE.equals(request.emergencyDispatched()));
        }
        if (request != null && request.resolutionNote() != null) {
            ps.setResolutionNote(trimOrNull(request.resolutionNote()));
        }
        if (request != null && request.falseAlarmReason() != null) {
            ps.setFalseAlarmReason(trimOrNull(request.falseAlarmReason()));
        }
        if (request != null && request.remeasureRequested() != null) {
            ps.setRemeasureRequested(request.remeasureRequested());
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
