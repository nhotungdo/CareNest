package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.PackagePurchaseRequest;
import com.carenest.backend.dto.response.CameraResponse;
import com.carenest.backend.dto.response.DeviceInventoryResponse;
import com.carenest.backend.dto.response.DeviceInventorySummaryResponse;
import com.carenest.backend.dto.response.PackagePurchaseResponse;
import com.carenest.backend.dto.response.SmartwatchResponse;
import com.carenest.backend.entity.Camera;
import com.carenest.backend.entity.DeviceInventory;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.enums.CameraStatus;
import com.carenest.backend.enums.DeviceInventoryStatus;
import com.carenest.backend.enums.DeviceInventoryType;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.CameraRepository;
import com.carenest.backend.repository.DeviceInventoryRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.DevicePackageService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DevicePackageServiceImpl implements DevicePackageService {
    private static final List<String> DEFAULT_ROOMS = List.of(
            "Phòng khách", "Phòng ngủ", "Phòng bếp", "Hành lang",
            "Phòng sinh hoạt", "Phòng ngủ 2", "Ban công", "Cổng trước");

    private final DeviceInventoryRepository inventoryRepository;
    private final ElderRepository elders;
    private final CameraRepository cameras;
    private final SmartwatchRepository smartwatches;
    private final UserDataAccess access;

    @Override
    public DeviceInventorySummaryResponse getInventorySummary(CustomUserDetails actor) {
        if (actor.role() != UserRole.MANAGER && actor.role() != UserRole.ADMIN) {
            throw new ForbiddenException();
        }
        List<DeviceInventory> all = inventoryRepository.findAllByOrderByDeviceTypeAscSerialNumberAsc();
        long totalCam = all.stream().filter(i -> i.getDeviceType() == DeviceInventoryType.CAMERA).count();
        long inStockCam = all.stream()
                .filter(i -> i.getDeviceType() == DeviceInventoryType.CAMERA
                        && i.getInventoryStatus() == DeviceInventoryStatus.IN_STOCK)
                .count();
        long assignedCam = all.stream()
                .filter(i -> i.getDeviceType() == DeviceInventoryType.CAMERA
                        && i.getInventoryStatus() == DeviceInventoryStatus.ASSIGNED)
                .count();
        long totalWatch = all.stream().filter(i -> i.getDeviceType() == DeviceInventoryType.SMARTWATCH).count();
        long inStockWatch = all.stream()
                .filter(i -> i.getDeviceType() == DeviceInventoryType.SMARTWATCH
                        && i.getInventoryStatus() == DeviceInventoryStatus.IN_STOCK)
                .count();
        long assignedWatch = all.stream()
                .filter(i -> i.getDeviceType() == DeviceInventoryType.SMARTWATCH
                        && i.getInventoryStatus() == DeviceInventoryStatus.ASSIGNED)
                .count();

        List<DeviceInventoryResponse> items = all.stream().map(this::toInventoryResponse).toList();
        return new DeviceInventorySummaryResponse(
                totalCam, inStockCam, assignedCam, totalWatch, inStockWatch, assignedWatch, items);
    }

    @Override
    @Transactional
    public PackagePurchaseResponse purchasePackage(CustomUserDetails actor, PackagePurchaseRequest request) {
        access.requireElderAccess(actor, request.elderId());
        Elder elder = elders.findById(request.elderId())
                .orElseThrow(() -> new ResourceNotFoundException("Elder not found"));

        int camCount = request.cameraCount() == null ? 1 : request.cameraCount();
        boolean withWatch = request.includeSmartwatch() == null || request.includeSmartwatch();
        if (camCount == 0 && !withWatch) {
            throw new BadRequestException("Gói thiết bị phải bao gồm ít nhất 1 Camera hoặc 1 Smartwatch");
        }
        if (withWatch && smartwatches.existsByElder_Id(elder.getId())) {
            throw new ConflictException("Hồ sơ này đã được cấp Smartwatch rồi");
        }

        LocalDateTime now = LocalDateTime.now();
        List<CameraResponse> provisionedCameras = new ArrayList<>();

        if (camCount > 0) {
            List<DeviceInventory> availableCams = new ArrayList<>(
                    inventoryRepository.findByDeviceTypeAndInventoryStatusOrderBySerialNumberAsc(
                            DeviceInventoryType.CAMERA, DeviceInventoryStatus.IN_STOCK));
            if (availableCams.size() < camCount) {
                throw new ConflictException(
                        "Kho Camera không đủ số lượng (còn " + availableCams.size() + " chiếc sẵn sàng)");
            }
            Collections.shuffle(availableCams);
            List<String> rooms = request.roomNames();

            for (int i = 0; i < camCount; i++) {
                DeviceInventory picked = availableCams.get(i);
                if (cameras.existsBySerialNumber(picked.getSerialNumber())) {
                    throw new ConflictException("Mã Camera " + picked.getSerialNumber() + " đã được gắn");
                }
                picked.setInventoryStatus(DeviceInventoryStatus.ASSIGNED);
                picked.setAssignedElder(elder);
                picked.setAssignedAt(now);
                inventoryRepository.save(picked);

                String room = (rooms != null && i < rooms.size() && rooms.get(i) != null && !rooms.get(i).isBlank())
                        ? rooms.get(i).trim()
                        : DEFAULT_ROOMS.get(i % DEFAULT_ROOMS.size());

                Camera camera = new Camera();
                camera.setElder(elder);
                camera.setSerialNumber(picked.getSerialNumber());
                camera.setRoomName(room);
                camera.setStreamRtspOrWebrtcUrl(
                        "webrtc://stream.eldercare.vn/live/" + picked.getSerialNumber().toLowerCase(Locale.ROOT));
                camera.setSendToMobileEnabled(true);
                camera.setSendToWebEnabled(true);
                camera.setStatus(CameraStatus.ONLINE);
                provisionedCameras.add(toCameraResponse(cameras.save(camera)));
            }
        }

        SmartwatchResponse provisionedWatch = null;
        if (withWatch) {
            List<DeviceInventory> availableWatches = new ArrayList<>(
                    inventoryRepository.findByDeviceTypeAndInventoryStatusOrderBySerialNumberAsc(
                            DeviceInventoryType.SMARTWATCH, DeviceInventoryStatus.IN_STOCK));
            if (availableWatches.isEmpty()) {
                throw new ConflictException("Kho Smartwatch đã hết thiết bị sẵn sàng");
            }
            Collections.shuffle(availableWatches);
            DeviceInventory pickedWatch = availableWatches.getFirst();
            if (smartwatches.existsBySerialNumber(pickedWatch.getSerialNumber())) {
                throw new ConflictException("Mã Smartwatch " + pickedWatch.getSerialNumber() + " đã được gắn");
            }
            pickedWatch.setInventoryStatus(DeviceInventoryStatus.ASSIGNED);
            pickedWatch.setAssignedElder(elder);
            pickedWatch.setAssignedAt(now);
            inventoryRepository.save(pickedWatch);

            Smartwatch watch = new Smartwatch();
            watch.setElder(elder);
            watch.setSerialNumber(pickedWatch.getSerialNumber());
            watch.setBatteryPercent(100);
            watch.setIsConnected(true);
            watch.setMinHeartRateSetup(50);
            watch.setMaxHeartRateSetup(110);
            watch.setMinSpo2Setup(94);
            watch.setLastSyncAt(now);
            provisionedWatch = toSmartwatchResponse(smartwatches.save(watch));
        }

        String packageTitle = (request.packageName() != null && !request.packageName().isBlank())
                ? request.packageName().trim()
                : String.format("Gói %d Camera%s", camCount, withWatch ? " + 1 Smartwatch" : "");

        return new PackagePurchaseResponse(
                elder.getId(),
                elder.getFullName(),
                packageTitle,
                provisionedCameras,
                provisionedWatch);
    }

    @Override
    @Transactional
    public void cancelPackage(CustomUserDetails actor, String elderId) {
        access.requireElderAccess(actor, elderId);
        elders.findById(elderId).orElseThrow(() -> new ResourceNotFoundException("Elder not found"));

        List<Camera> linkedCameras = cameras.findByElder_Id(elderId, Pageable.unpaged()).getContent();
        for (Camera cam : linkedCameras) {
            releaseInventorySerial(cam.getSerialNumber());
            cameras.delete(cam);
        }

        smartwatches.findByElder_Id(elderId).ifPresent(watch -> {
            releaseInventorySerial(watch.getSerialNumber());
            smartwatches.delete(watch);
        });
    }

    private void releaseInventorySerial(String serialNumber) {
        inventoryRepository.findBySerialNumber(serialNumber).ifPresent(item -> {
            item.setInventoryStatus(DeviceInventoryStatus.IN_STOCK);
            item.setAssignedElder(null);
            item.setAssignedAt(null);
            inventoryRepository.save(item);
        });
    }

    private DeviceInventoryResponse toInventoryResponse(DeviceInventory item) {
        Elder assigned = item.getAssignedElder();
        return new DeviceInventoryResponse(
                item.getId(),
                item.getDeviceType(),
                item.getSerialNumber(),
                item.getModelName(),
                item.getInventoryStatus(),
                assigned == null ? null : assigned.getId(),
                assigned == null ? null : assigned.getFullName(),
                item.getAssignedAt());
    }

    private CameraResponse toCameraResponse(Camera entity) {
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

    private SmartwatchResponse toSmartwatchResponse(Smartwatch entity) {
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
