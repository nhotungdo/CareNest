package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.ElderResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.Camera;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.entity.VitalRecord;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.repository.CameraRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.repository.VitalRecordRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ElderService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ElderServiceImpl implements ElderService {
    private final ElderRepository repository;
    private final CameraRepository cameras;
    private final SmartwatchRepository smartwatches;
    private final VitalRecordRepository vitalRecords;

    @Override
    public PageResponse<ElderResponse> list(CustomUserDetails actor, int page, int size) {
        var pageRequest = ApiPage.of(page, size);
        var elders = switch (actor.role()) {
            case FAMILY_MEMBER -> repository.findByFamilyMember_Id(actor.id(), pageRequest);
            case STAFF -> repository.findByAssignedStaff_Id(actor.id(), pageRequest);
            case MANAGER -> repository.findByManagedByManager_Id(actor.id(), pageRequest);
            default -> throw new ForbiddenException();
        };
        return PageResponse.from(elders.map(this::toResponse));
    }

    private ElderResponse toResponse(Elder entity) {
        FamilyMember guardian = entity.getFamilyMember();
        Camera cam = cameras.findFirstByElder_Id(entity.getId()).orElse(null);
        Smartwatch watch = smartwatches.findByElder_Id(entity.getId()).orElse(null);
        VitalRecord vital = vitalRecords.findFirstByElder_IdOrderByMeasuredAtDesc(entity.getId()).orElse(null);
        String guardianName = guardian == null ? null : guardian.getFullName();
        String guardianPhone = guardian == null ? null : guardian.getPhone();
        String camSerial = cam == null ? null : cam.getSerialNumber();
        String camRoom = cam == null ? null : cam.getRoomName();
        return new ElderResponse(
                entity.getId(),
                entity.getFullName(),
                entity.getGender(),
                entity.getProfileStatus(),
                entity.getDateOfBirth(),
                entity.getHomeAddress(),
                entity.getMedicalHistoryNotes(),
                entity.getLocalEmergencyPhone(),
                entity.getRelationshipWithFamily(),
                guardianName,
                guardianPhone,
                guardianName,
                guardianPhone,
                camSerial,
                camRoom,
                camSerial,
                camRoom,
                watch == null ? null : watch.getSerialNumber(),
                vital == null ? null : vital.getHeartRate(),
                vital == null ? null : vital.getSpo2(),
                watch == null ? null : watch.getBatteryPercent(),
                watch == null ? null : watch.getIsConnected());
    }
}
