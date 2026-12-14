package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.VitalSyncRequest;
import com.carenest.backend.dto.response.EmergencyAlertResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.VitalRecordResponse;
import com.carenest.backend.dto.response.VitalSyncResponse;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.EmergencyAlert;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.entity.VitalRecord;
import com.carenest.backend.enums.AlertSeverity;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.EmergencyAlertRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.repository.VitalRecordRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.AlertStreamService;
import com.carenest.backend.service.MonitoringShiftService;
import com.carenest.backend.service.VitalRecordService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VitalRecordServiceImpl implements VitalRecordService {
    private static final long VITAL_DEDUP_WINDOW_SECONDS = 120L;
    private static final List<AlertStatus> OPEN_STATUSES = List.of(AlertStatus.NEW, AlertStatus.PROCESSING);

    private final VitalRecordRepository repository;
    private final SmartwatchRepository smartwatches;
    private final EmergencyAlertRepository alerts;
    private final MonitoringShiftService shiftService;
    private final AlertStreamService streamService;
    private final UserDataAccess access;

    @Override
    public PageResponse<VitalRecordResponse> list(
            CustomUserDetails actor,
            String elderId,
            LocalDateTime from,
            LocalDateTime to,
            int page,
            int size) {
        access.requireElderAccess(actor, elderId);
        if (from != null || to != null) {
            LocalDateTime safeFrom = from != null ? from : LocalDateTime.now().minusDays(30);
            LocalDateTime safeTo = to != null ? to : LocalDateTime.now().plusMinutes(1);
            var records = repository.findByElder_IdAndMeasuredAtBetweenOrderByMeasuredAtDesc(
                    elderId, safeFrom, safeTo, ApiPage.of(page, size));
            return PageResponse.from(records.map(this::toResponse));
        }
        var records = repository.findByElder_IdAndSmartwatch_Elder_IdOrderByMeasuredAtDesc(
                elderId, elderId, ApiPage.of(page, size));
        return PageResponse.from(records.map(this::toResponse));
    }

    @Override
    @Transactional
    public VitalSyncResponse sync(CustomUserDetails actor, VitalSyncRequest request) {
        Smartwatch watch = smartwatches.findById(request.smartwatchId())
                .orElseThrow(() -> new ResourceNotFoundException("Smartwatch not found"));
        access.requireElderAccess(actor, watch.getElder().getId());

        if (!Boolean.TRUE.equals(watch.getIsConnected())) {
            throw new BadRequestException("Smartwatch is disconnected; cannot sync vital signs");
        }

        boolean violated = request.heartRate() < watch.getMinHeartRateSetup()
                || request.heartRate() > watch.getMaxHeartRateSetup()
                || request.spo2() < watch.getMinSpo2Setup();

        var record = new VitalRecord();
        record.setSmartwatch(watch);
        record.setElder(watch.getElder());
        record.setHeartRate(request.heartRate());
        record.setSpo2(request.spo2());
        record.setIsViolated(violated);
        VitalRecord savedRecord = repository.save(record);

        LocalDateTime now = LocalDateTime.now();
        if (request.batteryPercent() != null) {
            watch.setBatteryPercent(request.batteryPercent());
        }
        watch.setLastSyncAt(now);
        smartwatches.save(watch);

        String alertId = null;
        if (violated) {
            Elder elder = watch.getElder();
            String summary = String.format(
                    "Nhịp tim %d bpm · SpO2 %d%% vượt ngưỡng (%d–%d bpm / ≥%d%%)",
                    request.heartRate(),
                    request.spo2(),
                    watch.getMinHeartRateSetup(),
                    watch.getMaxHeartRateSetup(),
                    watch.getMinSpo2Setup());

            Optional<EmergencyAlert> existing = alerts
                    .findFirstByElder_IdAndTriggerSourceAndAlertStatusInAndLastTriggeredAtAfterOrderByLastTriggeredAtDesc(
                            elder.getId(),
                            AlertTriggerSource.WATCH_VITAL_VIOLATION,
                            OPEN_STATUSES,
                            now.minusSeconds(VITAL_DEDUP_WINDOW_SECONDS));

            if (existing.isPresent()) {
                EmergencyAlert alert = existing.get();
                int count = alert.getOccurrenceCount() == null ? 1 : alert.getOccurrenceCount();
                alert.setOccurrenceCount(count + 1);
                alert.setLastTriggeredAt(now);
                alert.setDescription(summary);
                EmergencyAlert savedAlert = alerts.save(alert);
                alertId = savedAlert.getId();
                streamService.broadcast("alert.deduplicated", toAlertResponse(savedAlert, true));
            } else {
                var alert = new EmergencyAlert();
                alert.setElder(elder);
                alert.setSmartwatch(watch);
                alert.setTriggerSource(AlertTriggerSource.WATCH_VITAL_VIOLATION);
                alert.setSeverity(AlertSeverity.HIGH);
                alert.setWatchVoiceAsked(false);
                alert.setElderRespondedOnWatch(false);
                alert.setAlertStatus(AlertStatus.NEW);
                alert.setOccurrenceCount(1);
                alert.setLastTriggeredAt(now);
                alert.setDescription(summary);
                shiftService.findResponsibleStaffForElder(elder.getId())
                        .or(() -> Optional.ofNullable(elder.getAssignedStaff()))
                        .ifPresent(alert::setAssignedStaff);
                EmergencyAlert savedAlert = alerts.save(alert);
                alertId = savedAlert.getId();
                streamService.broadcast("alert.created", toAlertResponse(savedAlert, false));
            }
        }

        return new VitalSyncResponse(
                toResponse(savedRecord),
                violated,
                violated,
                alertId,
                watch.getBatteryPercent(),
                now);
    }

    private VitalRecordResponse toResponse(VitalRecord entity) {
        return new VitalRecordResponse(
                entity.getId(),
                entity.getElder().getId(),
                entity.getHeartRate(),
                entity.getSpo2(),
                entity.getIsViolated(),
                entity.getMeasuredAt());
    }

    private EmergencyAlertResponse toAlertResponse(EmergencyAlert entity, boolean deduplicated) {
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
                null,
                null,
                entity.getOccurrenceCount(),
                entity.getLastTriggeredAt(),
                entity.getIsSimulated(),
                entity.getDescription(),
                elder.getFullName(),
                deduplicated,
                null);
    }
}
