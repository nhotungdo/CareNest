package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.AcknowledgeHandoverRequest;
import com.carenest.backend.dto.request.CreateShiftHandoverRequest;
import com.carenest.backend.dto.response.EmergencyDispatchLogResponse;
import com.carenest.backend.dto.response.ShiftBriefingResponse;
import com.carenest.backend.dto.response.ShiftHandoverResponse;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.EmergencyAlert;
import com.carenest.backend.entity.EmergencyDispatchLog;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.MonitoringShift;
import com.carenest.backend.entity.MonitoringShiftElder;
import com.carenest.backend.entity.ProblemSolving;
import com.carenest.backend.entity.ShiftHandover;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.entity.VitalRecord;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.HandoverStatus;
import com.carenest.backend.enums.ProblemSolvingAction;
import com.carenest.backend.enums.ShiftStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.enums.WorkShift;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.EmergencyAlertRepository;
import com.carenest.backend.repository.EmergencyDispatchLogRepository;
import com.carenest.backend.repository.MonitoringShiftRepository;
import com.carenest.backend.repository.ProblemSolvingRepository;
import com.carenest.backend.repository.ShiftHandoverRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.repository.VitalRecordRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ShiftHandoverService;
import com.carenest.backend.service.StaffAttendanceService;
import org.springframework.beans.factory.annotation.Autowired;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ShiftHandoverServiceImpl implements ShiftHandoverService {
    private static final List<AlertStatus> OPEN_STATUSES = List.of(AlertStatus.NEW, AlertStatus.PROCESSING);
    private static final int LOW_BATTERY_THRESHOLD = 25;

    private final ShiftHandoverRepository handovers;
    private final MonitoringShiftRepository shifts;
    private final StaffRepository staffs;
    private final ElderRepository elders;
    private final EmergencyAlertRepository alerts;

    @Autowired(required = false)
    private StaffAttendanceService staffAttendanceService;

    private void requireActiveShift(CustomUserDetails actor) {
        if (staffAttendanceService != null) {
            staffAttendanceService.requireActiveShiftNow(actor);
        }
    }
    private final ProblemSolvingRepository problemSolvings;
    private final EmergencyDispatchLogRepository dispatchLogs;
    private final SmartwatchRepository smartwatches;
    private final VitalRecordRepository vitalRecords;
    private final ObjectMapper mapper;

    /**
     * Tổng hợp toàn bộ dữ liệu thật từ MySQL phục vụ Dashboard Họp ca & Bàn giao ca:
     * KPI ca, sự cố đang mở, điều phối 115 trong ngày, thiết bị & sinh tồn hộ trực và biên bản bàn giao.
     */
    /** Tổng hợp dữ liệu họp ca (số hộ trực, sự cố đang mở cần bàn giao, biên bản ca trước chờ ký) theo ngày & ca trực. */
    @Override
    public ShiftBriefingResponse getBriefing(CustomUserDetails actor, LocalDate date, WorkShift workShift) {
        if (actor.role() != UserRole.STAFF) {
            throw new ForbiddenException();
        }
        LocalDate targetDate = date == null ? LocalDate.now() : date;
        LocalDateTime dayStart = targetDate.atStartOfDay();
        LocalDateTime dayEnd = targetDate.plusDays(1).atStartOfDay().minusNanos(1);
        Set<String> allowedElderIds = staffAttendanceService == null
                ? null
                : staffAttendanceService.getActiveShiftElderIds(actor.id());

        List<EmergencyAlert> openAlertRows = alerts.findByAlertStatusInOrderByLastTriggeredAtDesc(OPEN_STATUSES)
                .stream()
                .filter(a -> allowedElderIds == null || allowedElderIds.contains(a.getElder().getId()))
                .toList();
        Set<String> openAlertElderIds = openAlertRows.stream()
                .map(a -> a.getElder().getId())
                .collect(Collectors.toSet());

        List<ShiftBriefingResponse.OpenAlertItem> openAlertItems = openAlertRows.stream()
                .map(a -> {
                    ProblemSolving latest = problemSolvings.findFirstByAlert_IdOrderBySolvedAtDesc(a.getId()).orElse(null);
                    return new ShiftBriefingResponse.OpenAlertItem(
                            a.getId(),
                            a.getElder().getId(),
                            a.getElder().getFullName(),
                            a.getTriggerSource(),
                            a.getSeverity(),
                            a.getAlertStatus(),
                            a.getOccurrenceCount(),
                            a.getAssignedStaff() == null ? null : a.getAssignedStaff().getFullName(),
                            latest == null || latest.getStaff() == null ? null : latest.getStaff().getFullName(),
                            a.getDescription(),
                            a.getLastTriggeredAt());
                })
                .toList();

        List<EmergencyAlert> dayAlerts = alerts.findByCreatedAtBetweenOrderByLastTriggeredAtDesc(dayStart, dayEnd)
                .stream()
                .filter(a -> allowedElderIds == null || allowedElderIds.contains(a.getElder().getId()))
                .toList();
        int resolvedToday = 0;
        int falseAlarmCount = 0;
        for (EmergencyAlert a : dayAlerts) {
            if (a.getAlertStatus() == AlertStatus.RESOLVED) {
                resolvedToday++;
                ProblemSolving latest = problemSolvings.findFirstByAlert_IdOrderBySolvedAtDesc(a.getId()).orElse(null);
                if (latest != null && latest.getActionTaken() == ProblemSolvingAction.FALSE_ALARM) {
                    falseAlarmCount++;
                }
            }
        }

        List<EmergencyDispatchLog> dayDispatches =
                dispatchLogs.findByDispatchedAtBetweenOrderByDispatchedAtDesc(dayStart, dayEnd)
                        .stream()
                        .filter(d -> allowedElderIds == null
                                || (d.getAlert() != null && allowedElderIds.contains(d.getAlert().getElder().getId())))
                        .toList();
        List<EmergencyDispatchLogResponse> dispatchResponses = dayDispatches.stream()
                .map(this::toDispatchResponse)
                .toList();

        List<ProblemSolving> remeasureRows =
                problemSolvings.findByRemeasureRequestedTrueAndSolvedAtBetweenOrderBySolvedAtDesc(dayStart, dayEnd)
                        .stream()
                        .filter(ps -> allowedElderIds == null
                                || allowedElderIds.contains(ps.getAlert().getElder().getId()))
                        .toList();
        Set<String> remeasureElderIds = remeasureRows.stream()
                .map(ps -> ps.getAlert().getElder().getId())
                .collect(Collectors.toSet());

        // Tổng hợp người cao tuổi trong ca trực hiện tại của Staff (không lộ hộ của Staff khác)
        Map<String, Elder> elderMap = new LinkedHashMap<>();
        if (allowedElderIds != null) {
            for (String eid : allowedElderIds) {
                elders.findById(eid).ifPresent(e -> elderMap.putIfAbsent(e.getId(), e));
            }
        } else {
            List<MonitoringShift> dayShifts = shifts.findByShiftDateAndShiftStatusNot(targetDate, ShiftStatus.CANCELLED);
            for (MonitoringShift sh : dayShifts) {
                if (workShift != null && sh.getWorkShift() != workShift) {
                    continue;
                }
                for (MonitoringShiftElder link : sh.getShiftElders()) {
                    Elder e = link.getElder();
                    elderMap.putIfAbsent(e.getId(), e);
                }
            }
            if (elderMap.isEmpty()) {
                for (Elder e : elders.findAll()) {
                    elderMap.putIfAbsent(e.getId(), e);
                }
            }
        }

        List<ShiftBriefingResponse.ElderHealthItem> healthList = new ArrayList<>();
        int deviceAttentionCount = 0;
        for (Elder elder : elderMap.values()) {
            FamilyMember guardian = elder.primaryGuardian();
            Smartwatch watch = smartwatches.findByElder_Id(elder.getId()).orElse(null);
            VitalRecord vital = vitalRecords.findFirstByElder_IdOrderByMeasuredAtDesc(elder.getId()).orElse(null);

            boolean watchDisconnected = watch != null && Boolean.FALSE.equals(watch.getIsConnected());
            boolean lowBattery = watch != null && watch.getBatteryPercent() != null
                    && watch.getBatteryPercent() < LOW_BATTERY_THRESHOLD;
            boolean vitalViolated = vital != null && Boolean.TRUE.equals(vital.getIsViolated());
            boolean remeasure = remeasureElderIds.contains(elder.getId());
            boolean hasOpenAlert = openAlertElderIds.contains(elder.getId());
            boolean needsAttention = hasOpenAlert || remeasure || watchDisconnected
                    || lowBattery || vitalViolated;
            if (needsAttention) {
                deviceAttentionCount++;
            }

            healthList.add(new ShiftBriefingResponse.ElderHealthItem(
                    elder.getId(),
                    elder.getFullName(),
                    elder.getHomeAddress(),
                    guardian == null ? null : guardian.getFullName(),
                    guardian == null ? null : guardian.getPhone(),
                    null,
                    null,
                    null,
                    vital == null ? null : vital.getHeartRate(),
                    vital == null ? null : vital.getSpo2(),
                    vital == null ? null : vital.getIsViolated(),
                    watch == null ? null : watch.getBatteryPercent(),
                    watch == null ? null : watch.getIsConnected(),
                    remeasure,
                    hasOpenAlert,
                    needsAttention));
        }
        healthList.sort(Comparator.comparing(ShiftBriefingResponse.ElderHealthItem::needsAttention).reversed()
                .thenComparing(ShiftBriefingResponse.ElderHealthItem::hasOpenAlert).reversed());

        List<ShiftHandoverResponse> handoverList = list(targetDate, workShift);
        int pendingHandovers = (int) handoverList.stream()
                .filter(h -> h.handoverStatus() == HandoverStatus.SUBMITTED).count();
        int ackHandovers = (int) handoverList.stream()
                .filter(h -> h.handoverStatus() == HandoverStatus.ACKNOWLEDGED).count();

        var kpi = new ShiftBriefingResponse.KpiSummary(
                openAlertItems.size(),
                resolvedToday,
                dispatchResponses.size(),
                falseAlarmCount,
                deviceAttentionCount,
                remeasureElderIds.size(),
                pendingHandovers,
                ackHandovers);

        return new ShiftBriefingResponse(
                targetDate,
                workShift,
                kpi,
                openAlertItems,
                dispatchResponses,
                healthList,
                handoverList);
    }

    /** Lấy danh sách biên bản họp ca theo ngày và loại ca (hoặc 20 biên bản gần nhất nếu không lọc). */
    @Override
    public List<ShiftHandoverResponse> list(LocalDate date, WorkShift workShift) {
        List<ShiftHandover> rows;
        if (date != null && workShift != null) {
            rows = handovers.findByShiftDateAndWorkShiftOrderByCreatedAtDesc(date, workShift);
        } else if (date != null) {
            rows = handovers.findByShiftDateOrderByCreatedAtDesc(date);
        } else {
            rows = handovers.findTop20ByOrderByCreatedAtDesc();
        }
        return rows.stream().map(this::toHandoverResponse).toList();
    }

    /** Nhân viên ca trước tạo biên bản họp ca & bàn giao ca, tự chụp snapshot sự cố tồn đọng từ MySQL. */
    /** Tạo biên bản họp ca & bàn giao ca mới ở trạng thái chờ ca sau xác nhận (UC-20). */
    @Override
    @Transactional
    public ShiftHandoverResponse create(CustomUserDetails actor, CreateShiftHandoverRequest request) {
        if (actor.role() != UserRole.STAFF) {
            throw new ForbiddenException();
        }
        requireActiveShift(actor);
        Staff staff = staffs.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);

        ShiftHandover entity = new ShiftHandover();
        if (request.shiftId() != null && !request.shiftId().isBlank()) {
            MonitoringShift shift = shifts.findById(request.shiftId())
                    .orElseThrow(ResourceNotFoundException::new);
            entity.setShift(shift);
        }
        LocalDate shiftDate = request.shiftDate();
        LocalDateTime dayStart = shiftDate.atStartOfDay();
        LocalDateTime dayEnd = shiftDate.plusDays(1).atStartOfDay().minusNanos(1);

        int openCount = alerts.findByAlertStatusInOrderByLastTriggeredAtDesc(OPEN_STATUSES).size();
        int dispatchedCount = dispatchLogs.findByDispatchedAtBetweenOrderByDispatchedAtDesc(dayStart, dayEnd).size();

        entity.setShiftDate(shiftDate);
        entity.setWorkShift(request.workShift());
        entity.setHandedOverByStaff(staff);
        entity.setHandoverStatus(HandoverStatus.SUBMITTED);
        entity.setOpenAlertsSnapshot(openCount);
        entity.setDispatched115Snapshot(dispatchedCount);
        entity.setSummaryNote(request.summaryNote().trim());
        entity.setUrgentCasesNote(trimOrNull(request.urgentCasesNote()));
        entity.setDeviceIssuesNote(trimOrNull(request.deviceIssuesNote()));
        if (request.checklist() != null && !request.checklist().isEmpty()) {
            entity.setChecklistJson(mapper.valueToTree(request.checklist()));
        }
        entity.setCreatedAt(LocalDateTime.now());

        return toHandoverResponse(handovers.save(entity));
    }

    /** Nhân viên ca sau xác nhận đã nhận bàn giao ca; chặn tự xác nhận hoặc xác nhận trùng (409 Conflict). */
    /** Staff ca tiếp theo ký xác nhận đã tiếp nhận biên bản bàn giao từ ca trước. */
    @Override
    @Transactional
    public ShiftHandoverResponse acknowledge(
            CustomUserDetails actor, String id, AcknowledgeHandoverRequest request) {
        if (actor.role() != UserRole.STAFF) {
            throw new ForbiddenException();
        }
        requireActiveShift(actor);
        ShiftHandover entity = handovers.findById(id).orElseThrow(ResourceNotFoundException::new);
        if (entity.getHandoverStatus() == HandoverStatus.ACKNOWLEDGED) {
            throw new ConflictException("Shift handover has already been acknowledged");
        }
        if (entity.getHandedOverByStaff().getId().equals(actor.id())) {
            throw new ConflictException("Cannot acknowledge your own shift handover");
        }

        Staff receiver = staffs.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
        entity.setReceivedByStaff(receiver);
        entity.setHandoverStatus(HandoverStatus.ACKNOWLEDGED);
        entity.setReceiverNote(trimOrNull(request == null ? null : request.receiverNote()));
        entity.setAcknowledgedAt(LocalDateTime.now());

        return toHandoverResponse(handovers.save(entity));
    }

    private ShiftHandoverResponse toHandoverResponse(ShiftHandover entity) {
        List<ShiftHandoverResponse.ChecklistItemResponse> checklist = new ArrayList<>();
        JsonNode node = entity.getChecklistJson();
        if (node != null && node.isArray()) {
            node.forEach(item -> {
                String label = item.path("label").asText("");
                if (!label.isBlank()) {
                    checklist.add(new ShiftHandoverResponse.ChecklistItemResponse(
                            label, item.path("checked").asBoolean(false)));
                }
            });
        }
        Staff from = entity.getHandedOverByStaff();
        Staff to = entity.getReceivedByStaff();
        return new ShiftHandoverResponse(
                entity.getId(),
                entity.getShift() == null ? null : entity.getShift().getId(),
                entity.getShiftDate(),
                entity.getWorkShift(),
                from == null ? null : from.getId(),
                from == null ? null : from.getFullName(),
                from == null ? null : from.getStaffCode(),
                to == null ? null : to.getId(),
                to == null ? null : to.getFullName(),
                entity.getHandoverStatus(),
                entity.getOpenAlertsSnapshot(),
                entity.getDispatched115Snapshot(),
                entity.getSummaryNote(),
                entity.getUrgentCasesNote(),
                entity.getDeviceIssuesNote(),
                checklist,
                entity.getReceiverNote(),
                entity.getCreatedAt(),
                entity.getAcknowledgedAt());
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

    private String trimOrNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
