package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.VitalSyncRequest;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.VitalRecordResponse;
import com.carenest.backend.dto.response.VitalSyncResponse;
import com.carenest.backend.entity.EmergencyAlert;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.entity.VitalRecord;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.EmergencyAlertRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.repository.VitalRecordRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.VitalRecordService;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VitalRecordServiceImpl implements VitalRecordService {
    private final VitalRecordRepository repository;
    private final SmartwatchRepository smartwatches;
    private final EmergencyAlertRepository alerts;
    private final UserDataAccess access;

    @Override
    public PageResponse<VitalRecordResponse> list(CustomUserDetails actor, String elderId, int page, int size) {
        access.requireElderAccess(actor, elderId);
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
            var alert = new EmergencyAlert();
            alert.setElder(watch.getElder());
            alert.setSmartwatch(watch);
            alert.setTriggerSource(AlertTriggerSource.WATCH_VITAL_VIOLATION);
            alert.setWatchVoiceAsked(false);
            alert.setElderRespondedOnWatch(false);
            alert.setAlertStatus(AlertStatus.NEW);
            alertId = alerts.save(alert).getId();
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
}
