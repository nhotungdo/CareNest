package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.CameraLinkRequest;
import com.carenest.backend.dto.request.CameraStatusUpdateRequest;
import com.carenest.backend.dto.response.CameraMonitorInfoResponse;
import com.carenest.backend.dto.response.CameraResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.Camera;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.entity.VitalRecord;
import com.carenest.backend.enums.CameraStatus;
import com.carenest.backend.enums.DeviceInventoryStatus;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.CameraRepository;
import com.carenest.backend.repository.DeviceInventoryRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.repository.VitalRecordRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.CameraService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CameraServiceImpl implements CameraService {
    private final CameraRepository repository;
    private final ElderRepository elders;
    private final DeviceInventoryRepository inventoryRepository;
    private final SmartwatchRepository smartwatches;
    private final VitalRecordRepository vitalRecords;
    private final UserDataAccess access;

    @Override
    public PageResponse<CameraResponse> list(CustomUserDetails actor, String elderId, int page, int size) {
        access.requireElderAccess(actor, elderId);
        var cameras = repository.findByElder_Id(elderId, ApiPage.of(page, size));
        return PageResponse.from(cameras.map(this::toResponse));
    }

    @Override
    public CameraResponse get(CustomUserDetails actor, String id) {
        Camera camera = findCamera(id);
        access.requireElderAccess(actor, camera.getElder().getId());
        return toResponse(camera);
    }

    @Override
    public CameraMonitorInfoResponse getMonitorInfo(CustomUserDetails actor, String id) {
        Camera camera = findCamera(id);
        access.requireElderAccess(actor, camera.getElder().getId());
        return buildMonitorInfo(camera);
    }

    @Override
    public CameraMonitorInfoResponse getMonitorInfoBySerial(CustomUserDetails actor, String serialNumber) {
        Camera camera = repository.findFirstBySerialNumberIgnoreCase(serialNumber.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Camera not found"));
        access.requireElderAccess(actor, camera.getElder().getId());
        return buildMonitorInfo(camera);
    }

    private CameraMonitorInfoResponse buildMonitorInfo(Camera camera) {
        Elder elder = camera.getElder();
        FamilyMember family = elder.getFamilyMember();
        Smartwatch watch = smartwatches.findByElder_Id(elder.getId()).orElse(null);
        VitalRecord vital = vitalRecords.findFirstByElder_IdOrderByMeasuredAtDesc(elder.getId()).orElse(null);

        return new CameraMonitorInfoResponse(
                camera.getId(),
                camera.getSerialNumber(),
                camera.getRoomName(),
                camera.getStatus(),
                camera.getInstalledAt(),
                watch == null ? null : watch.getId(),
                watch == null ? null : watch.getSerialNumber(),
                watch == null ? null : watch.getBatteryPercent(),
                watch == null ? null : watch.getIsConnected(),
                elder.getId(),
                elder.getFullName(),
                elder.getDateOfBirth(),
                elder.getGender() == null ? null : elder.getGender().name(),
                elder.getPhone(),
                elder.getHomeAddress(),
                elder.getMedicalHistoryNotes(),
                elder.getLocalEmergencyPhone(),
                elder.getRelationshipWithFamily(),
                family == null ? null : family.getFullName(),
                family == null ? null : family.getPhone(),
                elder.getAssignedStaff() == null ? null : elder.getAssignedStaff().getFullName(),
                vital == null ? null : vital.getHeartRate(),
                vital == null ? null : vital.getSpo2(),
                vital == null ? null : vital.getIsViolated(),
                vital == null ? null : vital.getMeasuredAt());
    }

    @Override
    @Transactional
    public CameraResponse link(CustomUserDetails actor, CameraLinkRequest request) {
        access.requireElderAccess(actor, request.elderId());
        var elder = elders.findById(request.elderId())
                .orElseThrow(() -> new ResourceNotFoundException("Elder not found"));
        String serial = request.serialNumber().trim();
        if (repository.existsBySerialNumberIgnoreCase(serial)
                || repository.existsBySerialNumber(serial)
                || smartwatches.existsBySerialNumberIgnoreCase(serial)) {
            throw new ConflictException("Thiết bị có mã Serial \"" + serial + "\" đã được gắn cho người khác");
        }
        inventoryRepository.findFirstBySerialNumberIgnoreCase(serial)
                .or(() -> inventoryRepository.findBySerialNumber(serial))
                .ifPresent(item -> {
                    if (item.getInventoryStatus() == DeviceInventoryStatus.MAINTENANCE) {
                        throw new ConflictException("Thiết bị \"" + serial + "\" đang trong trạng thái bảo trì");
                    }
                    if (item.getAssignedElder() != null && !item.getAssignedElder().getId().equals(elder.getId())) {
                        throw new ConflictException(
                                "Thiết bị \"" + serial + "\" đã được gắn cho hồ sơ khác, không thể gắn cho 2 người");
                    }
                    item.setInventoryStatus(DeviceInventoryStatus.ASSIGNED);
                    item.setAssignedElder(elder);
                    if (item.getAssignedAt() == null) {
                        item.setAssignedAt(java.time.LocalDateTime.now());
                    }
                    inventoryRepository.save(item);
                });

        var camera = new Camera();
        camera.setElder(elder);
        camera.setSerialNumber(serial);
        camera.setRoomName(request.roomName().trim());
        camera.setStreamRtspOrWebrtcUrl(request.streamRtspOrWebrtcUrl().trim());
        camera.setSendToMobileEnabled(request.sendToMobileEnabled() == null || request.sendToMobileEnabled());
        camera.setSendToWebEnabled(request.sendToWebEnabled() == null || request.sendToWebEnabled());
        camera.setStatus(CameraStatus.ONLINE);
        return toResponse(repository.save(camera));
    }

    @Override
    @Transactional
    public CameraResponse updateStatus(CustomUserDetails actor, String id, CameraStatusUpdateRequest request) {
        Camera camera = findCamera(id);
        access.requireElderAccess(actor, camera.getElder().getId());
        camera.setStatus(request.status());
        if (request.sendToMobileEnabled() != null) {
            camera.setSendToMobileEnabled(request.sendToMobileEnabled());
        }
        if (request.sendToWebEnabled() != null) {
            camera.setSendToWebEnabled(request.sendToWebEnabled());
        }
        return toResponse(repository.save(camera));
    }

    @Override
    @Transactional
    public void unlink(CustomUserDetails actor, String id) {
        Camera camera = findCamera(id);
        access.requireElderAccess(actor, camera.getElder().getId());
        String serial = camera.getSerialNumber();
        repository.delete(camera);
        inventoryRepository.findBySerialNumber(serial).ifPresent(item -> {
            item.setInventoryStatus(DeviceInventoryStatus.IN_STOCK);
            item.setAssignedElder(null);
            item.setAssignedAt(null);
            inventoryRepository.save(item);
        });
    }

    private Camera findCamera(String id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Camera not found"));
    }

    private CameraResponse toResponse(Camera entity) {
        return new CameraResponse(
                entity.getId(),
                entity.getElder().getId(),
                entity.getSerialNumber(),
                entity.getRoomName(),
                entity.getSendToMobileEnabled(),
                entity.getSendToWebEnabled(),
                entity.getStatus(),
                entity.getInstalledAt());
    }
}
