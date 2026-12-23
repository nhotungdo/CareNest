package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.DeviceInventoryImportRequest;
import com.carenest.backend.dto.request.DeviceInventoryUpsertRequest;
import com.carenest.backend.dto.request.PackagePurchaseRequest;
import com.carenest.backend.dto.response.DeviceInventoryImportResponse;
import com.carenest.backend.dto.response.DeviceInventoryResponse;
import com.carenest.backend.dto.response.DeviceInventorySummaryResponse;
import com.carenest.backend.dto.response.PackagePurchaseResponse;
import com.carenest.backend.dto.response.SmartwatchResponse;
import com.carenest.backend.entity.DeviceInventory;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.enums.DeviceInventoryStatus;
import com.carenest.backend.enums.DeviceInventoryType;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.DeviceInventoryRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.DevicePackageService;
import com.carenest.backend.service.DeviceReturnInspectionService;
import com.carenest.backend.service.PackagePolicyAndRevenueService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DevicePackageServiceImpl implements DevicePackageService {
    private final DeviceInventoryRepository inventoryRepository;
    private final ElderRepository elders;
    private final SmartwatchRepository smartwatches;
    private final UserDataAccess access;
    private final PackagePolicyAndRevenueService policyAndRevenueService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private DeviceReturnInspectionService deviceReturnInspectionService;

    @Override
    public DeviceInventorySummaryResponse getInventorySummary(CustomUserDetails actor) {
        if (actor.role() != UserRole.MANAGER && actor.role() != UserRole.ADMIN) {
            throw new ForbiddenException();
        }
        List<DeviceInventory> allWatches = inventoryRepository.findAllByOrderByDeviceTypeAscSerialNumberAsc()
                .stream()
                .filter(i -> i.getDeviceType() == DeviceInventoryType.SMARTWATCH)
                .toList();
        long totalWatch = allWatches.size();
        long inStockWatch = allWatches.stream()
                .filter(i -> i.getInventoryStatus() == DeviceInventoryStatus.IN_STOCK)
                .count();
        long assignedWatch = allWatches.stream()
                .filter(i -> i.getInventoryStatus() == DeviceInventoryStatus.ASSIGNED)
                .count();

        List<DeviceInventoryResponse> items = allWatches.stream().map(this::toInventoryResponse).toList();
        return new DeviceInventorySummaryResponse(
                0, 0, 0, totalWatch, inStockWatch, assignedWatch, items);
    }

    @Override
    public byte[] exportInventoryExcel(CustomUserDetails actor) {
        return exportInventoryExcel(actor, null, null, null);
    }

    @Override
    public byte[] exportInventoryExcel(
            CustomUserDetails actor,
            DeviceInventoryType deviceType,
            DeviceInventoryStatus status,
            List<String> serials) {
        requireInventoryAccess(actor);
        List<DeviceInventory> all = inventoryRepository.findAllByOrderByDeviceTypeAscSerialNumberAsc();

        List<DeviceInventory> selected;
        if (serials != null && !serials.isEmpty()) {
            Map<String, DeviceInventory> bySerial = new HashMap<>();
            for (DeviceInventory item : all) {
                if (item.getSerialNumber() != null) {
                    bySerial.put(item.getSerialNumber().trim().toUpperCase(Locale.ROOT), item);
                }
            }
            selected = new ArrayList<>();
            Set<String> added = new HashSet<>();
            for (String raw : serials) {
                if (raw == null || raw.isBlank()) {
                    continue;
                }
                String key = raw.trim().toUpperCase(Locale.ROOT);
                DeviceInventory match = bySerial.get(key);
                if (match != null && added.add(key)) {
                    selected.add(match);
                }
            }
        } else {
            selected = all;
        }

        List<DeviceInventory> filtered = selected.stream()
                .filter(i -> i.getDeviceType() == DeviceInventoryType.SMARTWATCH)
                .filter(i -> deviceType == null || i.getDeviceType() == deviceType)
                .filter(i -> status == null || i.getInventoryStatus() == status)
                .toList();
        return DeviceInventoryExcelSupport.buildWorkbook(filtered);
    }

    @Override
    @Transactional
    public DeviceInventoryResponse createInventoryItem(CustomUserDetails actor, DeviceInventoryUpsertRequest request) {
        requireInventoryAccess(actor);
        if (request.deviceType() == DeviceInventoryType.CAMERA) {
            throw new BadRequestException("Hệ thống hiện chỉ hỗ trợ thiết bị Smartwatch AI.");
        }
        String serial = request.serialNumber().trim();
        if (isSerialDuplicateInSystem(serial)) {
            throw new ConflictException("Mã Serial \"" + serial + "\" đã tồn tại trong kho hoặc đang hoạt động trên hệ thống");
        }
        LocalDateTime now = LocalDateTime.now();
        DeviceInventory item = new DeviceInventory();
        item.setCreatedAt(now);
        applyUpsert(item, DeviceInventoryType.SMARTWATCH, serial, request.modelName().trim(),
                request.inventoryStatus(), request.assignedElderId(), now);
        return toInventoryResponse(inventoryRepository.save(item));
    }

    @Override
    @Transactional
    public DeviceInventoryResponse updateInventoryItem(
            CustomUserDetails actor, String id, DeviceInventoryUpsertRequest request) {
        requireInventoryAccess(actor);
        if (request.deviceType() == DeviceInventoryType.CAMERA) {
            throw new BadRequestException("Hệ thống hiện chỉ hỗ trợ thiết bị Smartwatch AI.");
        }
        DeviceInventory item = inventoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thiết bị trong kho"));
        String serial = request.serialNumber().trim();
        inventoryRepository.findFirstBySerialNumberIgnoreCase(serial)
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new ConflictException("Mã Serial \"" + serial + "\" đã thuộc về thiết bị khác");
                });
        if (!serial.equalsIgnoreCase(item.getSerialNumber())
                && smartwatches.existsBySerialNumberIgnoreCase(serial)) {
            throw new ConflictException("Mã Serial \"" + serial + "\" đang được gắn cho hồ sơ khác");
        }
        applyUpsert(item, DeviceInventoryType.SMARTWATCH, serial, request.modelName().trim(),
                request.inventoryStatus(), request.assignedElderId(), LocalDateTime.now());
        return toInventoryResponse(inventoryRepository.save(item));
    }

    @Override
    @Transactional
    public void deleteInventoryItem(CustomUserDetails actor, String id) {
        requireInventoryAccess(actor);
        DeviceInventory item = inventoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thiết bị trong kho"));
        if (item.getInventoryStatus() == DeviceInventoryStatus.ASSIGNED && item.getAssignedElder() != null) {
            throw new ConflictException("Không thể xóa thiết bị đang gắn với hồ sơ người dùng. Vui lòng gỡ gán trước.");
        }
        inventoryRepository.delete(item);
    }

    @Override
    @Transactional
    public DeviceInventoryImportResponse importInventory(
            CustomUserDetails actor, DeviceInventoryImportRequest request) {
        requireInventoryAccess(actor);
        LocalDateTime now = LocalDateTime.now();

        Set<String> seenInBatch = new HashSet<>();
        Set<String> existingUpper = new HashSet<>();
        for (DeviceInventory existingItem : inventoryRepository.findAllByOrderByDeviceTypeAscSerialNumberAsc()) {
            if (existingItem.getSerialNumber() != null) {
                existingUpper.add(existingItem.getSerialNumber().trim().toUpperCase(Locale.ROOT));
            }
        }

        List<String> duplicateSerials = new ArrayList<>();
        for (DeviceInventoryImportRequest.Item row : request.items()) {
            String serial = row.serialNumber().trim();
            String key = serial.toUpperCase(Locale.ROOT);
            boolean duplicateInBatch = !seenInBatch.add(key);
            boolean duplicateInSystem = existingUpper.contains(key) || isSerialDuplicateInSystem(serial);
            if ((duplicateInBatch || duplicateInSystem) && !duplicateSerials.contains(serial)) {
                duplicateSerials.add(serial);
            }
        }
        if (!duplicateSerials.isEmpty()) {
            throw new ConflictException(
                    "Phát hiện mã Serial bị trùng (đã có trong file hoặc hệ thống): "
                            + String.join(", ", duplicateSerials));
        }

        int created = 0;
        for (DeviceInventoryImportRequest.Item row : request.items()) {
            if (row.deviceType() == DeviceInventoryType.CAMERA) {
                throw new BadRequestException("Hệ thống hiện chỉ hỗ trợ nhập kho thiết bị Smartwatch AI.");
            }
            String serial = row.serialNumber().trim();
            String modelName = row.modelName().trim();
            DeviceInventoryType type = inferDeviceType(modelName, serial);

            DeviceInventory item = new DeviceInventory();
            item.setDeviceType(type);
            item.setSerialNumber(serial);
            item.setModelName(modelName);
            item.setCreatedAt(now);
            assignElderToInventory(item, row.assignedElderId(), null, now);
            inventoryRepository.save(item);
            created++;
        }

        if (request.totalCostVnd() != null && request.totalCostVnd() > 0 && policyAndRevenueService != null) {
            String noteText = (request.supplierNote() != null && !request.supplierNote().isBlank())
                    ? request.supplierNote().trim()
                    : String.format("Thanh toán hóa đơn nhập kho %d thiết bị từ nhà cung cấp", created);
            policyAndRevenueService.createManagerTransaction(
                    actor,
                    new PackagePolicyAndRevenueService.CreateTransactionRequest(
                            null,
                            "SUPPLIER_PURCHASE",
                            "OUTFLOW",
                            null,
                            String.format("Chi nhập kho %d thiết bị nhà cung cấp", created),
                            request.totalCostVnd(),
                            null,
                            "A",
                            0,
                            "COMPLETED",
                            "BANK_TRANSFER",
                            noteText));
        }

        return new DeviceInventoryImportResponse(created, 0, getInventorySummary(actor));
    }

    private boolean isSerialDuplicateInSystem(String serial) {
        return inventoryRepository.findFirstBySerialNumberIgnoreCase(serial).isPresent()
                || inventoryRepository.findBySerialNumber(serial).isPresent()
                || smartwatches.existsBySerialNumberIgnoreCase(serial)
                || smartwatches.existsBySerialNumber(serial);
    }

    private void requireInventoryAccess(CustomUserDetails actor) {
        if (actor == null || (actor.role() != UserRole.MANAGER && actor.role() != UserRole.ADMIN)) {
            throw new ForbiddenException();
        }
    }

    private void applyUpsert(
            DeviceInventory item,
            DeviceInventoryType deviceType,
            String serial,
            String modelName,
            DeviceInventoryStatus requestedStatus,
            String assignedElderId,
            LocalDateTime now) {
        item.setDeviceType(deviceType);
        item.setSerialNumber(serial);
        item.setModelName(modelName);
        assignElderToInventory(item, assignedElderId, requestedStatus, now);
    }

    private void assignElderToInventory(
            DeviceInventory item,
            String assignedElderId,
            DeviceInventoryStatus requestedStatus,
            LocalDateTime now) {
        String cleanElderId = assignedElderId == null ? "" : assignedElderId.trim();
        if (!cleanElderId.isEmpty()) {
            Elder elder = resolveElder(cleanElderId);
            String targetElderId = elder.getId();
            if (item.getAssignedElder() != null && !targetElderId.equals(item.getAssignedElder().getId())) {
                throw new ConflictException(
                        "Thiết bị \"" + item.getSerialNumber() + "\" đã được gắn cho hồ sơ \""
                                + item.getAssignedElder().getFullName()
                                + "\". Không thể gắn trùng 1 thiết bị cho 2 người, vui lòng gỡ gán trước.");
            }
            smartwatches.findFirstBySerialNumberIgnoreCase(item.getSerialNumber())
                    .filter(watch -> watch.getElder() != null && !targetElderId.equals(watch.getElder().getId()))
                    .ifPresent(watch -> {
                        throw new ConflictException(
                                "Thiết bị \"" + item.getSerialNumber() + "\" đang liên kết với hồ sơ khác.");
                    });

            boolean elderChanged = item.getAssignedElder() == null
                    || !targetElderId.equals(item.getAssignedElder().getId());
            item.setAssignedElder(elder);
            if (elderChanged || item.getAssignedAt() == null) {
                item.setAssignedAt(resolveAssignedAt(item, now));
            }
            item.setInventoryStatus(requestedStatus == DeviceInventoryStatus.MAINTENANCE
                    ? DeviceInventoryStatus.MAINTENANCE
                    : DeviceInventoryStatus.ASSIGNED);
            syncActiveDeviceForElder(item, elder, now);
        } else {
            item.setAssignedElder(null);
            item.setAssignedAt(null);
            item.setInventoryStatus(requestedStatus == DeviceInventoryStatus.MAINTENANCE
                    ? DeviceInventoryStatus.MAINTENANCE
                    : DeviceInventoryStatus.IN_STOCK);
            removeActiveDeviceBySerial(item.getSerialNumber());
        }
    }

    private Elder resolveElder(String idOrShortCode) {
        String clean = idOrShortCode.trim();
        var direct = elders.findById(clean);
        if (direct.isPresent()) {
            return direct.get();
        }
        String normalized = DeviceInventoryExcelSupport.formatShortUserId(clean);
        if (clean.matches("^[uU]\\d+$")) {
            long num = Long.parseLong(clean.substring(1));
            String sequentialUuid = String.format("e0000000-0000-0000-0000-%012d", num);
            var bySeqUuid = elders.findById(sequentialUuid);
            if (bySeqUuid.isPresent()) {
                return bySeqUuid.get();
            }
            for (Elder candidate : elders.findAll()) {
                if (normalized.equalsIgnoreCase(DeviceInventoryExcelSupport.formatShortUserId(candidate.getId()))) {
                    return candidate;
                }
            }
        }
        throw new ResourceNotFoundException("Không tìm thấy hồ sơ người dùng với ID: " + clean);
    }

    private void syncActiveDeviceForElder(DeviceInventory item, Elder elder, LocalDateTime now) {
        String serial = item.getSerialNumber();
        if (item.getDeviceType() == DeviceInventoryType.SMARTWATCH) {
            var existingBySerial = smartwatches.findFirstBySerialNumberIgnoreCase(serial);
            if (existingBySerial.isEmpty()) {
                smartwatches.findByElder_Id(elder.getId()).ifPresent(other -> {
                    if (!other.getSerialNumber().equalsIgnoreCase(serial)) {
                        throw new ConflictException(
                                "Hồ sơ \"" + elder.getFullName() + "\" đã gắn Smartwatch \""
                                        + other.getSerialNumber() + "\". Vui lòng gỡ đồng hồ cũ trước.");
                    }
                });
                Smartwatch watch = new Smartwatch();
                watch.setElder(elder);
                watch.setSerialNumber(serial);
                watch.setBatteryPercent(100);
                watch.setIsConnected(true);
                watch.setMinHeartRateSetup(50);
                watch.setMaxHeartRateSetup(100);
                watch.setMinSpo2Setup(94);
                watch.setLastSyncAt(now);
                smartwatches.save(watch);
            }
        }
    }

    private void removeActiveDeviceBySerial(String serial) {
        if (serial == null || serial.isBlank()) {
            return;
        }
        smartwatches.findFirstBySerialNumberIgnoreCase(serial).ifPresent(smartwatches::delete);
    }

    private DeviceInventoryType inferDeviceType(String modelName, String serial) {
        return DeviceInventoryType.SMARTWATCH;
    }

    @Override
    @Transactional
    public PackagePurchaseResponse purchasePackage(CustomUserDetails actor, PackagePurchaseRequest request) {
        access.requireElderAccess(actor, request.elderId());
        Elder elder = elders.findById(request.elderId())
                .orElseThrow(() -> new ResourceNotFoundException("Elder not found"));

        boolean withWatch = request.includeSmartwatch() == null || request.includeSmartwatch();
        if (!withWatch) {
            throw new BadRequestException("Gói thiết bị phải bao gồm Smartwatch AI");
        }
        if (smartwatches.existsByElder_Id(elder.getId())) {
            throw new ConflictException("Hồ sơ này đã được cấp Smartwatch rồi");
        }

        LocalDateTime now = LocalDateTime.now();
        SmartwatchResponse provisionedWatch = null;
        if (withWatch) {
            List<DeviceInventory> availableWatches = new ArrayList<>(
                    inventoryRepository.findByDeviceTypeAndInventoryStatusOrderBySerialNumberAsc(
                            DeviceInventoryType.SMARTWATCH, DeviceInventoryStatus.IN_STOCK)
                            .stream()
                            .filter(item -> item.getAssignedElder() == null
                                    && !smartwatches.existsBySerialNumberIgnoreCase(item.getSerialNumber())
                                    && !smartwatches.existsBySerialNumber(item.getSerialNumber()))
                            .toList());
            if (availableWatches.isEmpty()) {
                throw new ConflictException("Kho Smartwatch đã hết thiết bị sẵn sàng");
            }
            Collections.shuffle(availableWatches);
            DeviceInventory pickedWatch = availableWatches.getFirst();
            if (pickedWatch.getInventoryStatus() != DeviceInventoryStatus.IN_STOCK
                    || pickedWatch.getAssignedElder() != null
                    || smartwatches.existsBySerialNumberIgnoreCase(pickedWatch.getSerialNumber())
                    || smartwatches.existsBySerialNumber(pickedWatch.getSerialNumber())) {
                throw new ConflictException("Mã Smartwatch " + pickedWatch.getSerialNumber() + " đã được gắn cho người khác");
            }
            pickedWatch.setInventoryStatus(DeviceInventoryStatus.ASSIGNED);
            pickedWatch.setAssignedElder(elder);
            pickedWatch.setAssignedAt(resolveAssignedAt(pickedWatch, now));
            inventoryRepository.save(pickedWatch);

            Smartwatch watch = new Smartwatch();
            watch.setElder(elder);
            watch.setSerialNumber(pickedWatch.getSerialNumber());
            watch.setBatteryPercent(100);
            watch.setIsConnected(true);
            watch.setMinHeartRateSetup(50);
            watch.setMaxHeartRateSetup(100);
            watch.setMinSpo2Setup(94);
            watch.setLastSyncAt(now);
            provisionedWatch = toSmartwatchResponse(smartwatches.save(watch));
        }

        String packageTitle = (request.packageName() != null && !request.packageName().isBlank())
                ? request.packageName().trim()
                : "Gói Smartwatch AI";

        String familyId = elder.getFamilyMember() != null ? elder.getFamilyMember().getId()
                : (actor.role() == UserRole.FAMILY_MEMBER ? actor.id() : null);
        policyAndRevenueService.recordPackagePurchase(
                familyId,
                elder.getId(),
                elder.getFullName(),
                packageTitle,
                request.packageCode(),
                request.amountPaidVnd(),
                0,
                withWatch);

        return new PackagePurchaseResponse(
                elder.getId(),
                elder.getFullName(),
                packageTitle,
                provisionedWatch);
    }

    @Override
    @Transactional
    public void cancelPackage(CustomUserDetails actor, String elderId) {
        access.requireElderAccess(actor, elderId);
        Elder elder = elders.findById(elderId).orElseThrow(() -> new ResourceNotFoundException("Elder not found"));

        final String[] watchSerialHolder = {null};
        smartwatches.findByElder_Id(elderId).ifPresent(watch -> {
            watchSerialHolder[0] = watch.getSerialNumber();
            if (deviceReturnInspectionService == null) {
                releaseInventorySerial(watch.getSerialNumber());
            }
            smartwatches.delete(watch);
        });

        String familyId = elder.getFamilyMember() != null ? elder.getFamilyMember().getId()
                : (actor.role() == UserRole.FAMILY_MEMBER ? actor.id() : null);
        if (deviceReturnInspectionService != null) {
            deviceReturnInspectionService.createReturnFromCancellation(
                    familyId,
                    elder.getId(),
                    elder.getFullName(),
                    Collections.emptyList(),
                    watchSerialHolder[0],
                    null,
                    null);
        } else {
            policyAndRevenueService.recordPackageCancellation(
                    familyId, elder.getId(), elder.getFullName(), 3, "A", 0);
        }
    }

    private void releaseInventorySerial(String serialNumber) {
        inventoryRepository.findBySerialNumber(serialNumber).ifPresent(item -> {
            item.setInventoryStatus(DeviceInventoryStatus.IN_STOCK);
            item.setAssignedElder(null);
            item.setAssignedAt(null);
            inventoryRepository.save(item);
        });
    }

    private LocalDateTime resolveAssignedAt(DeviceInventory item, LocalDateTime now) {
        LocalDateTime createdAt = item.getCreatedAt();
        return (createdAt != null && now.isBefore(createdAt)) ? createdAt : now;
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
                item.getAssignedAt(),
                item.getCreatedAt());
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
