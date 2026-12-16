package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.SmartwatchLinkRequest;
import com.carenest.backend.dto.request.SmartwatchStatusUpdateRequest;
import com.carenest.backend.dto.request.SmartwatchThresholdRequest;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.SmartwatchResponse;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.enums.DeviceInventoryStatus;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.DeviceInventoryRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.SmartwatchService;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SmartwatchServiceImpl implements SmartwatchService {
    private final SmartwatchRepository repository;
    private final ElderRepository elders;
    private final DeviceInventoryRepository inventoryRepository;
    private final UserDataAccess access;

    @Override
    public PageResponse<SmartwatchResponse> list(CustomUserDetails actor, String elderId, int page, int size) {
        access.requireElderAccess(actor, elderId);
        var watches = repository.findByElder_Id(elderId, ApiPage.of(page, size));
        return PageResponse.from(watches.map(this::toResponse));
    }

    @Override
    public SmartwatchResponse get(CustomUserDetails actor, String id) {
        Smartwatch watch = findWatch(id);
        access.requireElderAccess(actor, watch.getElder().getId());
        return toResponse(watch);
    }

    @Override
    @Transactional
    public SmartwatchResponse link(CustomUserDetails actor, SmartwatchLinkRequest request) {
        access.requireElderAccess(actor, request.elderId());
        var elder = elders.findById(request.elderId())
                .orElseThrow(() -> new ResourceNotFoundException("Elder not found"));
        if (repository.existsByElder_Id(elder.getId())) {
            throw new ConflictException("Elder already has a linked smartwatch");
        }
        String serial = request.serialNumber().trim();
        if (repository.existsBySerialNumberIgnoreCase(serial)
                || repository.existsBySerialNumber(serial)) {
            throw new ConflictException("Smartwatch serial number already exists");
        }
        LocalDateTime now = LocalDateTime.now();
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
                        item.setAssignedAt(now);
                    }
                    inventoryRepository.save(item);
                });

        int minHr = request.minHeartRateSetup() != null ? request.minHeartRateSetup() : 50;
        int maxHr = request.maxHeartRateSetup() != null ? request.maxHeartRateSetup() : 100;
        int minSpo2 = request.minSpo2Setup() != null ? request.minSpo2Setup() : 94;
        validateThresholds(minHr, maxHr);

        var watch = new Smartwatch();
        watch.setElder(elder);
        watch.setSerialNumber(serial);
        watch.setBatteryPercent(request.batteryPercent() != null ? request.batteryPercent() : 100);
        watch.setIsConnected(request.isConnected() == null || request.isConnected());
        watch.setMinHeartRateSetup(minHr);
        watch.setMaxHeartRateSetup(maxHr);
        watch.setMinSpo2Setup(minSpo2);
        watch.setLastSyncAt(LocalDateTime.now());
        return toResponse(repository.save(watch));
    }

    @Override
    @Transactional
    public SmartwatchResponse updateStatus(CustomUserDetails actor, String id, SmartwatchStatusUpdateRequest request) {
        Smartwatch watch = findWatch(id);
        access.requireElderAccess(actor, watch.getElder().getId());
        watch.setIsConnected(request.isConnected());
        if (request.batteryPercent() != null) {
            watch.setBatteryPercent(request.batteryPercent());
        }
        return toResponse(repository.save(watch));
    }

    @Override
    @Transactional
    public SmartwatchResponse updateThresholds(CustomUserDetails actor, String id, SmartwatchThresholdRequest request) {
        Smartwatch watch = findWatch(id);
        access.requireElderAccess(actor, watch.getElder().getId());
        validateThresholds(request.minHeartRateSetup(), request.maxHeartRateSetup());
        watch.setMinHeartRateSetup(request.minHeartRateSetup());
        watch.setMaxHeartRateSetup(request.maxHeartRateSetup());
        watch.setMinSpo2Setup(request.minSpo2Setup());
        return toResponse(repository.save(watch));
    }

    @Override
    @Transactional
    public void unlink(CustomUserDetails actor, String id) {
        Smartwatch watch = findWatch(id);
        access.requireElderAccess(actor, watch.getElder().getId());
        String serial = watch.getSerialNumber();
        repository.delete(watch);
        inventoryRepository.findBySerialNumber(serial).ifPresent(item -> {
            item.setInventoryStatus(DeviceInventoryStatus.IN_STOCK);
            item.setAssignedElder(null);
            item.setAssignedAt(null);
            inventoryRepository.save(item);
        });
    }

    private Smartwatch findWatch(String id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Smartwatch not found"));
    }

    private static void validateThresholds(int minHr, int maxHr) {
        if (minHr >= maxHr) {
            throw new BadRequestException("Minimum heart rate must be less than maximum heart rate");
        }
    }

    private SmartwatchResponse toResponse(Smartwatch entity) {
        return new SmartwatchResponse(
                entity.getId(),
                entity.getElder().getId(),
                entity.getSerialNumber(),
                entity.getBatteryPercent(),
                entity.getIsConnected(),
                entity.getMinHeartRateSetup(),
                entity.getMaxHeartRateSetup(),
                entity.getMinSpo2Setup(),
                entity.getLastSyncAt());
    }
}
