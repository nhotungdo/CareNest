package com.carenest.backend.service.impl;

import com.carenest.backend.entity.Camera;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.enums.DeviceInventoryStatus;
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
import com.carenest.backend.service.DeviceReturnInspectionService;
import com.carenest.backend.service.PackagePolicyAndRevenueService;
import com.carenest.backend.service.PackagePolicyAndRevenueService.DepreciationPreviewResponse;
import com.carenest.backend.service.PackagePolicyAndRevenueService.PolicyConfig;
import com.carenest.backend.service.PackagePolicyAndRevenueService.PolicyResponse;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DeviceReturnInspectionServiceImpl implements DeviceReturnInspectionService {
    private static final String STATUS_PENDING_INSPECTION = "PENDING_INSPECTION";
    private static final String STATUS_INSPECTED_READY = "INSPECTED_READY";
    private static final String STATUS_REFUNDED = "REFUNDED";

    private final JdbcTemplate jdbc;
    private final ElderRepository elders;
    private final CameraRepository cameras;
    private final SmartwatchRepository smartwatches;
    private final DeviceInventoryRepository inventoryRepository;
    private final PackagePolicyAndRevenueService policyService;
    private final AtomicBoolean schemaReady = new AtomicBoolean(false);

    private void ensureSchema() {
        if (schemaReady.get()) {
            return;
        }
        synchronized (schemaReady) {
            if (schemaReady.get()) {
                return;
            }
            jdbc.execute("""
                    CREATE TABLE IF NOT EXISTS financial_transactions (
                        id CHAR(36) NOT NULL PRIMARY KEY,
                        transaction_code VARCHAR(40) NOT NULL UNIQUE,
                        family_member_id CHAR(36) NULL,
                        elder_id CHAR(36) NULL,
                        elder_name VARCHAR(120) NULL,
                        category VARCHAR(32) NOT NULL,
                        direction VARCHAR(16) NOT NULL,
                        package_code VARCHAR(40) NULL,
                        title VARCHAR(200) NOT NULL,
                        gross_amount_vnd BIGINT NOT NULL,
                        depreciation_amount_vnd BIGINT NOT NULL DEFAULT 0,
                        damage_deduction_vnd BIGINT NOT NULL DEFAULT 0,
                        accessory_deduction_vnd BIGINT NOT NULL DEFAULT 0,
                        upgrade_fund_vnd BIGINT NOT NULL DEFAULT 0,
                        net_amount_vnd BIGINT NOT NULL,
                        months_used INT NULL,
                        condition_grade VARCHAR(10) NULL,
                        missing_accessories INT NOT NULL DEFAULT 0,
                        status VARCHAR(20) NOT NULL DEFAULT 'COMPLETED',
                        payment_method VARCHAR(32) NOT NULL DEFAULT 'QR_TRANSFER',
                        note VARCHAR(500) NULL,
                        created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                        updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                        KEY ix_fin_tx_family (family_member_id, created_at),
                        KEY ix_fin_tx_elder (elder_id, created_at),
                        KEY ix_fin_tx_status (status, created_at)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                    """);
            jdbc.execute("""
                    CREATE TABLE IF NOT EXISTS device_return_inspections (
                        id CHAR(36) NOT NULL PRIMARY KEY,
                        request_code VARCHAR(40) NOT NULL UNIQUE,
                        elder_id CHAR(36) NOT NULL,
                        elder_name VARCHAR(120) NULL,
                        family_member_id CHAR(36) NULL,
                        package_code VARCHAR(40) NOT NULL DEFAULT 'TRIAL_3M',
                        package_name VARCHAR(200) NULL,
                        device_price_vnd BIGINT NOT NULL DEFAULT 6000000,
                        expected_camera_count INT NOT NULL DEFAULT 0,
                        expected_watch_count INT NOT NULL DEFAULT 0,
                        expected_total_devices INT NOT NULL DEFAULT 0,
                        received_camera_count INT NOT NULL DEFAULT 0,
                        received_watch_count INT NOT NULL DEFAULT 0,
                        quantity_complete BOOLEAN NOT NULL DEFAULT FALSE,
                        returned_serials TEXT NULL,
                        return_reason VARCHAR(40) NOT NULL DEFAULT 'END_OF_CYCLE',
                        months_used INT NOT NULL DEFAULT 3,
                        condition_grade VARCHAR(10) NOT NULL DEFAULT 'A',
                        missing_accessories INT NOT NULL DEFAULT 0,
                        remaining_rate_percent DOUBLE NOT NULL DEFAULT 70.0,
                        base_remaining_vnd BIGINT NOT NULL DEFAULT 0,
                        depreciation_vnd BIGINT NOT NULL DEFAULT 0,
                        damage_deduction_percent INT NOT NULL DEFAULT 0,
                        damage_deduction_vnd BIGINT NOT NULL DEFAULT 0,
                        accessory_deduction_vnd BIGINT NOT NULL DEFAULT 0,
                        net_refund_vnd BIGINT NOT NULL DEFAULT 0,
                        status VARCHAR(32) NOT NULL DEFAULT 'PENDING_INSPECTION',
                        inspection_note VARCHAR(500) NULL,
                        financial_transaction_id CHAR(36) NULL,
                        inspected_by VARCHAR(120) NULL,
                        inspected_at DATETIME NULL,
                        refunded_at DATETIME NULL,
                        created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                        KEY ix_ret_insp_elder (elder_id, created_at),
                        KEY ix_ret_insp_status (status, created_at)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                    """);
            jdbc.execute("""
                    CREATE TABLE IF NOT EXISTS user_notifications (
                        id CHAR(36) NOT NULL PRIMARY KEY,
                        family_member_id CHAR(36) NULL,
                        elder_id CHAR(36) NULL,
                        category VARCHAR(32) NOT NULL DEFAULT 'PAYMENT',
                        title VARCHAR(200) NOT NULL,
                        body VARCHAR(600) NOT NULL,
                        reference_code VARCHAR(40) NULL,
                        amount_vnd BIGINT NOT NULL DEFAULT 0,
                        is_read BOOLEAN NOT NULL DEFAULT FALSE,
                        created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                        KEY ix_usr_notif_family (family_member_id, created_at),
                        KEY ix_usr_notif_elder (elder_id, created_at)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                    """);
            schemaReady.set(true);
        }
    }

    @Override
    @Transactional
    public ReturnInspectionSummaryResponse listInspections(CustomUserDetails actor) {
        requireManagerOrAdmin(actor);
        ensureSchema();
        PolicyConfig cfg = loadPolicyConfig();
        List<ActiveCycleView> activeCycles = syncExpiredCyclesAndBuildActiveList(cfg);
        List<ReturnInspectionView> items = queryInspections("");

        int pending = 0;
        int ready = 0;
        int refunded = 0;
        long totalRefunded = 0;
        long totalDeducted = 0;
        for (ReturnInspectionView item : items) {
            if (STATUS_PENDING_INSPECTION.equals(item.status())) {
                pending++;
            } else if (STATUS_INSPECTED_READY.equals(item.status())) {
                ready++;
            } else if (STATUS_REFUNDED.equals(item.status())) {
                refunded++;
                totalRefunded += item.netRefundVnd();
                totalDeducted += item.depreciationVnd() + item.damageDeductionVnd() + item.accessoryDeductionVnd();
            }
        }
        return new ReturnInspectionSummaryResponse(
                pending, ready, refunded, totalRefunded, totalDeducted, items, activeCycles);
    }

    private List<ActiveCycleView> syncExpiredCyclesAndBuildActiveList(PolicyConfig cfg) {
        Map<String, List<String>> elderCams = new LinkedHashMap<>();
        jdbc.query("SELECT elder_id, serial_number FROM cameras WHERE elder_id IS NOT NULL", rs -> {
            elderCams.computeIfAbsent(rs.getString("elder_id"), k -> new ArrayList<>())
                    .add(rs.getString("serial_number"));
        });
        Map<String, String> elderWatch = new LinkedHashMap<>();
        jdbc.query("SELECT elder_id, serial_number FROM smartwatches WHERE elder_id IS NOT NULL", rs -> {
            elderWatch.put(rs.getString("elder_id"), rs.getString("serial_number"));
        });

        Set<String> activeElderIds = new LinkedHashSet<>();
        activeElderIds.addAll(elderCams.keySet());
        activeElderIds.addAll(elderWatch.keySet());

        List<ActiveCycleView> activeCycles = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();

        for (String elderId : activeElderIds) {
            Elder elder = elders.findById(elderId).orElse(null);
            if (elder == null) {
                continue;
            }
            PackageSnapshot pkg = resolveLatestPackage(elderId, cfg);
            LocalDateTime registeredAt = pkg.startedAt() != null ? pkg.startedAt() : now;
            int cycleMonths = resolveCycleMonths(pkg.packageCode(), cfg);
            LocalDateTime cycleEndAt = registeredAt.plusMonths(cycleMonths);
            boolean expired = !now.isBefore(cycleEndAt);

            if (expired) {
                Integer existingCount = jdbc.queryForObject(
                        "SELECT COUNT(*) FROM device_return_inspections WHERE elder_id = ? AND created_at >= ?",
                        Integer.class, elderId, Timestamp.valueOf(registeredAt.minusMinutes(1)));
                if (existingCount == null || existingCount == 0) {
                    List<Camera> linkedCameras = cameras.findByElder_Id(elderId, Pageable.unpaged()).getContent();
                    Smartwatch linkedWatch = smartwatches.findByElder_Id(elderId).orElse(null);
                    List<String> camSerials = new ArrayList<>();
                    for (Camera cam : linkedCameras) {
                        camSerials.add(cam.getSerialNumber());
                        markInventoryMaintenance(cam.getSerialNumber());
                        cameras.delete(cam);
                    }
                    String watchSerial = null;
                    if (linkedWatch != null) {
                        watchSerial = linkedWatch.getSerialNumber();
                        markInventoryMaintenance(watchSerial);
                        smartwatches.delete(linkedWatch);
                    }
                    if (!camSerials.isEmpty() || watchSerial != null) {
                        String familyId = elder.getFamilyMember() != null ? elder.getFamilyMember().getId() : null;
                        createReturnFromCancellation(
                                familyId,
                                elderId,
                                elder.getFullName(),
                                camSerials,
                                watchSerial,
                                "END_OF_CYCLE",
                                cycleMonths);
                        continue;
                    }
                }
            }

            List<String> serials = new ArrayList<>(elderCams.getOrDefault(elderId, List.of()));
            String watchSn = elderWatch.get(elderId);
            if (watchSn != null && !watchSn.isBlank()) {
                serials.add(watchSn);
            }
            long daysRemaining = Math.max(0L, ChronoUnit.DAYS.between(now.toLocalDate(), cycleEndAt.toLocalDate()));
            activeCycles.add(new ActiveCycleView(
                    elderId,
                    elder.getFullName(),
                    pkg.packageCode(),
                    pkg.packageName(),
                    cycleMonths,
                    serials.size(),
                    String.join(", ", serials),
                    registeredAt,
                    cycleEndAt,
                    daysRemaining,
                    expired));
        }
        return activeCycles;
    }

    @Override
    @Transactional
    public ReturnInspectionView createReturnRequest(CustomUserDetails actor, CreateReturnRequest request) {
        requireManagerOrAdmin(actor);
        ensureSchema();
        if (request == null || request.elderId() == null || request.elderId().isBlank()) {
            throw new BadRequestException("Vui lòng chọn hồ sơ người cao tuổi");
        }
        Elder elder = elders.findById(request.elderId().trim())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hồ sơ người cao tuổi"));

        List<Camera> linkedCameras = cameras.findByElder_Id(elder.getId(), Pageable.unpaged()).getContent();
        Smartwatch linkedWatch = smartwatches.findByElder_Id(elder.getId()).orElse(null);

        List<String> camSerials = new ArrayList<>();
        for (Camera cam : linkedCameras) {
            camSerials.add(cam.getSerialNumber());
            markInventoryMaintenance(cam.getSerialNumber());
            cameras.delete(cam);
        }
        String watchSerial = null;
        if (linkedWatch != null) {
            watchSerial = linkedWatch.getSerialNumber();
            markInventoryMaintenance(watchSerial);
            smartwatches.delete(linkedWatch);
        }
        if (camSerials.isEmpty() && watchSerial == null) {
            throw new ConflictException("Hồ sơ này hiện chưa có thiết bị nào để thu hồi kiểm tra.");
        }

        String familyId = elder.getFamilyMember() != null ? elder.getFamilyMember().getId() : null;
        ReturnInspectionView created = createReturnFromCancellation(
                familyId,
                elder.getId(),
                elder.getFullName(),
                camSerials,
                watchSerial,
                request.returnReason(),
                request.monthsUsed());
        if (request.inspectionNote() != null && !request.inspectionNote().isBlank()) {
            jdbc.update("UPDATE device_return_inspections SET inspection_note = ? WHERE id = ?",
                    request.inspectionNote().trim(), created.id());
            return queryInspections("WHERE id = ?", created.id()).getFirst();
        }
        return created;
    }

    @Override
    @Transactional
    public ReturnInspectionView createReturnFromCancellation(
            String familyMemberId,
            String elderId,
            String elderName,
            List<String> cameraSerials,
            String watchSerial,
            String returnReason,
            Integer monthsUsed) {
        ensureSchema();
        PolicyConfig cfg = loadPolicyConfig();
        PackageSnapshot pkg = resolveLatestPackage(elderId, cfg);

        int expCams = cameraSerials == null ? 0 : cameraSerials.size();
        int expWatch = (watchSerial != null && !watchSerial.isBlank()) ? 1 : 0;
        int expTotal = expCams + expWatch;

        List<String> allSerials = new ArrayList<>();
        if (cameraSerials != null) {
            allSerials.addAll(cameraSerials);
        }
        if (watchSerial != null && !watchSerial.isBlank()) {
            allSerials.add(watchSerial);
        }
        for (String serial : allSerials) {
            markInventoryMaintenance(serial);
        }

        int resolvedMonths = (monthsUsed != null && monthsUsed > 0)
                ? Math.min(24, monthsUsed)
                : computeMonthsUsed(pkg.startedAt());
        int cycleMonths = resolveCycleMonths(pkg.packageCode(), cfg);
        String normalizedReason = normalizeReason(returnReason, resolvedMonths, cycleMonths);
        DepreciationPreviewResponse calc = calculateWithPolicy(cfg, pkg.devicePriceVnd(), resolvedMonths, "A", 0);

        String txId = UUID.randomUUID().toString();
        String txCode = "RET-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        String txTitle = String.format(
                "Chờ kiểm định trả %d thiết bị (%s · %d tháng)",
                expTotal,
                "EARLY_CANCEL".equals(normalizedReason) ? "Hủy sớm" : "Hết chu kỳ",
                resolvedMonths);
        jdbc.update("""
                INSERT INTO financial_transactions (
                    id, transaction_code, family_member_id, elder_id, elder_name,
                    category, direction, package_code, title,
                    gross_amount_vnd, depreciation_amount_vnd, damage_deduction_vnd,
                    accessory_deduction_vnd, upgrade_fund_vnd, net_amount_vnd,
                    months_used, condition_grade, missing_accessories,
                    status, payment_method, note
                ) VALUES (?, ?, ?, ?, ?, 'TRIAL_RETURN_REFUND', 'REFUND', ?, ?, ?, ?, 0, 0, ?, ?, ?, 'A', 0, 'PENDING', 'BANK_REFUND', ?)
                """,
                txId,
                txCode,
                familyMemberId,
                elderId,
                elderName,
                pkg.packageCode(),
                txTitle,
                calc.devicePriceVnd(),
                calc.depreciationVnd(),
                cfg.trialReturnFundShareVnd(),
                calc.netRefundVnd(),
                resolvedMonths,
                "Đang chờ Manager kiểm tra tình trạng & số lượng thiết bị trước khi hoàn tiền");

        String id = UUID.randomUUID().toString();
        String reqCode = "RMA-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        jdbc.update("""
                INSERT INTO device_return_inspections (
                    id, request_code, elder_id, elder_name, family_member_id,
                    package_code, package_name, device_price_vnd,
                    expected_camera_count, expected_watch_count, expected_total_devices,
                    received_camera_count, received_watch_count, quantity_complete,
                    returned_serials, return_reason, months_used, condition_grade, missing_accessories,
                    remaining_rate_percent, base_remaining_vnd, depreciation_vnd,
                    damage_deduction_percent, damage_deduction_vnd, accessory_deduction_vnd, net_refund_vnd,
                    status, inspection_note, financial_transaction_id
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, FALSE, ?, ?, ?, 'A', 0, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                id,
                reqCode,
                elderId,
                elderName,
                familyMemberId,
                pkg.packageCode(),
                pkg.packageName(),
                calc.devicePriceVnd(),
                expCams,
                expWatch,
                expTotal,
                expCams,
                expWatch,
                String.join(", ", allSerials),
                normalizedReason,
                resolvedMonths,
                calc.remainingRatePercent(),
                calc.baseRemainingVnd(),
                calc.depreciationVnd(),
                calc.damageDeductionPercent(),
                calc.damageDeductionVnd(),
                calc.accessoryDeductionVnd(),
                calc.netRefundVnd(),
                STATUS_PENDING_INSPECTION,
                null,
                txId);

        List<ReturnInspectionView> savedRows = queryInspections("WHERE id = ?", id);
        if (!savedRows.isEmpty()) {
            return savedRows.getFirst();
        }
        return new ReturnInspectionView(
                id,
                reqCode,
                elderId,
                elderName,
                familyMemberId,
                pkg.packageCode(),
                pkg.packageName(),
                calc.devicePriceVnd(),
                expCams,
                expWatch,
                expTotal,
                expCams,
                expWatch,
                expCams + expWatch,
                false,
                String.join(", ", allSerials),
                normalizedReason,
                resolvedMonths,
                "",
                0,
                calc.remainingRatePercent(),
                calc.baseRemainingVnd(),
                calc.depreciationVnd(),
                calc.damageDeductionPercent(),
                calc.damageDeductionVnd(),
                calc.accessoryDeductionVnd(),
                calc.netRefundVnd(),
                STATUS_PENDING_INSPECTION,
                null,
                txId,
                null,
                null,
                null,
                LocalDateTime.now());
    }

    @Override
    @Transactional
    public ReturnInspectionView inspectReturn(CustomUserDetails actor, String id, InspectReturnRequest request) {
        requireManagerOrAdmin(actor);
        ensureSchema();
        ReturnInspectionView existing = findInspectionOrThrow(id);
        if (STATUS_REFUNDED.equals(existing.status())) {
            throw new ConflictException("Phiếu kiểm tra này đã hoàn tất hoàn tiền.");
        }

        PolicyConfig cfg = loadPolicyConfig();
        int recCams = request.receivedCameraCount() != null
                ? Math.max(0, request.receivedCameraCount())
                : existing.expectedCameraCount();
        int recWatch = request.receivedWatchCount() != null
                ? Math.max(0, request.receivedWatchCount())
                : existing.expectedWatchCount();
        boolean complete = (recCams >= existing.expectedCameraCount())
                && (recWatch >= existing.expectedWatchCount());

        int months = request.monthsUsed() != null && request.monthsUsed() > 0
                ? Math.min(24, request.monthsUsed())
                : existing.monthsUsed();
        if (request.conditionGrade() == null || request.conditionGrade().isBlank()) {
            throw new BadRequestException("Vui lòng chọn tình trạng thiết bị khi kiểm tra.");
        }
        String grade = normalizeGrade(request.conditionGrade());
        int missingAcc = request.missingAccessories() != null && request.missingAccessories() > 0
                ? request.missingAccessories()
                : 0;
        String reason = normalizeReason(
                request.returnReason() != null ? request.returnReason() : existing.returnReason(),
                months,
                cfg.trialMonths());

        DepreciationPreviewResponse calc = calculateWithPolicy(
                cfg, existing.devicePriceVnd(), months, grade, missingAcc);

        boolean canFinalizeRefund = complete || "LOST".equals(grade);
        boolean refundNow = Boolean.TRUE.equals(request.refundNow());
        if (refundNow && !canFinalizeRefund) {
            throw new ConflictException(
                    "Số lượng thiết bị nhận lại chưa đầy đủ ("
                            + (recCams + recWatch) + "/" + existing.expectedTotalDevices()
                            + "). Vui lòng kiểm tra đủ số lượng trước khi hoàn tiền.");
        }

        String nextStatus = refundNow
                ? STATUS_REFUNDED
                : (canFinalizeRefund ? STATUS_INSPECTED_READY : STATUS_PENDING_INSPECTION);
        String inspector = actor.fullName() != null && !actor.fullName().isBlank()
                ? actor.fullName()
                : actor.getUsername();
        LocalDateTime now = LocalDateTime.now();

        jdbc.update("""
                UPDATE device_return_inspections
                SET received_camera_count = ?,
                    received_watch_count = ?,
                    quantity_complete = ?,
                    return_reason = ?,
                    months_used = ?,
                    condition_grade = ?,
                    missing_accessories = ?,
                    remaining_rate_percent = ?,
                    base_remaining_vnd = ?,
                    depreciation_vnd = ?,
                    damage_deduction_percent = ?,
                    damage_deduction_vnd = ?,
                    accessory_deduction_vnd = ?,
                    net_refund_vnd = ?,
                    status = ?,
                    inspection_note = ?,
                    inspected_by = ?,
                    inspected_at = ?,
                    refunded_at = CASE WHEN ? THEN ? ELSE refunded_at END
                WHERE id = ?
                """,
                recCams,
                recWatch,
                canFinalizeRefund,
                reason,
                months,
                grade,
                missingAcc,
                calc.remainingRatePercent(),
                calc.baseRemainingVnd(),
                calc.depreciationVnd(),
                calc.damageDeductionPercent(),
                calc.damageDeductionVnd(),
                calc.accessoryDeductionVnd(),
                calc.netRefundVnd(),
                nextStatus,
                request.inspectionNote(),
                inspector,
                Timestamp.valueOf(now),
                refundNow,
                Timestamp.valueOf(now),
                id);

        if (refundNow) {
            applyInventoryOutcome(existing.returnedSerials(), grade);
            syncRefundTransaction(existing, calc, months, grade, missingAcc, cfg, true);
            sendRefundSuccessNotification(existing, calc.netRefundVnd(),
                    calc.depreciationVnd() + calc.damageDeductionVnd() + calc.accessoryDeductionVnd(),
                    months, grade);
        } else {
            syncRefundTransaction(existing, calc, months, grade, missingAcc, cfg, false);
        }

        return findInspectionOrThrow(id);
    }

    @Override
    @Transactional
    public ReturnInspectionView completeRefund(CustomUserDetails actor, String id) {
        requireManagerOrAdmin(actor);
        ensureSchema();
        ReturnInspectionView existing = findInspectionOrThrow(id);
        if (STATUS_REFUNDED.equals(existing.status())) {
            throw new ConflictException("Phiếu này đã được hoàn tiền trước đó.");
        }
        if (!existing.quantityComplete() && !"LOST".equals(existing.conditionGrade())) {
            throw new ConflictException(
                    "Chưa thể hoàn tiền: chưa kiểm tra đủ số lượng thiết bị ("
                            + existing.receivedTotalDevices() + "/" + existing.expectedTotalDevices() + ").");
        }
        if (STATUS_PENDING_INSPECTION.equals(existing.status()) && existing.inspectedAt() == null) {
            throw new ConflictException("Vui lòng kiểm tra tình trạng thiết bị trước khi xác nhận hoàn tiền.");
        }

        PolicyConfig cfg = loadPolicyConfig();
        DepreciationPreviewResponse calc = calculateWithPolicy(
                cfg, existing.devicePriceVnd(), existing.monthsUsed(), existing.conditionGrade(),
                existing.missingAccessories());
        LocalDateTime now = LocalDateTime.now();

        jdbc.update("""
                UPDATE device_return_inspections
                SET status = ?,
                    refunded_at = ?
                WHERE id = ?
                """,
                STATUS_REFUNDED,
                Timestamp.valueOf(now),
                id);

        applyInventoryOutcome(existing.returnedSerials(), existing.conditionGrade());
        syncRefundTransaction(existing, calc, existing.monthsUsed(), existing.conditionGrade(),
                existing.missingAccessories(), cfg, true);
        sendRefundSuccessNotification(existing, calc.netRefundVnd(),
                calc.depreciationVnd() + calc.damageDeductionVnd() + calc.accessoryDeductionVnd(),
                existing.monthsUsed(), existing.conditionGrade());

        return findInspectionOrThrow(id);
    }

    @Override
    @Transactional
    public List<UserNotificationView> listMyNotifications(CustomUserDetails actor) {
        if (actor == null || (actor.role() != UserRole.FAMILY_MEMBER && actor.role() != UserRole.ELDER)) {
            throw new ForbiddenException();
        }
        ensureSchema();
        backfillMissingRefundNotifications();

        String where = actor.role() == UserRole.FAMILY_MEMBER
                ? """
                  WHERE family_member_id = ?
                     OR elder_id IN (SELECT id FROM elders WHERE family_member_id = ?)
                     OR elder_id IN (SELECT elder_id FROM elder_guardians WHERE family_member_id = ?)
                  ORDER BY created_at DESC
                  """
                : "WHERE elder_id = ? ORDER BY created_at DESC";
        Object[] args = actor.role() == UserRole.FAMILY_MEMBER
                ? new Object[] {actor.id(), actor.id(), actor.id()}
                : new Object[] {actor.id()};

        return jdbc.query("""
                SELECT id, category, title, body, reference_code, amount_vnd, is_read, created_at
                FROM user_notifications
                """ + " " + where, (rs, rowNum) -> {
            Timestamp ts = rs.getTimestamp("created_at");
            return new UserNotificationView(
                    rs.getString("id"),
                    rs.getString("category"),
                    rs.getString("title"),
                    rs.getString("body"),
                    rs.getString("reference_code"),
                    rs.getLong("amount_vnd"),
                    rs.getBoolean("is_read"),
                    ts == null ? null : ts.toLocalDateTime());
        }, args);
    }

    @Override
    @Transactional
    public void markMyNotificationsRead(CustomUserDetails actor) {
        if (actor == null || (actor.role() != UserRole.FAMILY_MEMBER && actor.role() != UserRole.ELDER)) {
            throw new ForbiddenException();
        }
        ensureSchema();
        if (actor.role() == UserRole.FAMILY_MEMBER) {
            jdbc.update("""
                    UPDATE user_notifications
                    SET is_read = TRUE
                    WHERE family_member_id = ?
                       OR elder_id IN (SELECT id FROM elders WHERE family_member_id = ?)
                       OR elder_id IN (SELECT elder_id FROM elder_guardians WHERE family_member_id = ?)
                    """, actor.id(), actor.id(), actor.id());
        } else {
            jdbc.update("UPDATE user_notifications SET is_read = TRUE WHERE elder_id = ?", actor.id());
        }
    }

    private void backfillMissingRefundNotifications() {
        List<ReturnInspectionView> refundedItems = queryInspections("WHERE status = ?", STATUS_REFUNDED);
        for (ReturnInspectionView item : refundedItems) {
            long totalDeduct = item.depreciationVnd() + item.damageDeductionVnd() + item.accessoryDeductionVnd();
            sendRefundSuccessNotification(item, item.netRefundVnd(), totalDeduct, item.monthsUsed(),
                    item.conditionGrade());
        }
    }

    private void sendRefundSuccessNotification(
            ReturnInspectionView item, long netRefundVnd, long totalDeductedVnd, int months, String grade) {
        if (item == null || item.requestCode() == null || item.requestCode().isBlank()) {
            return;
        }
        Integer exists = jdbc.queryForObject(
                "SELECT COUNT(*) FROM user_notifications WHERE reference_code = ?",
                Integer.class, item.requestCode());
        if (exists != null && exists > 0) {
            return;
        }
        String familyMemberId = item.familyMemberId();
        if ((familyMemberId == null || familyMemberId.isBlank()) && item.elderId() != null) {
            familyMemberId = elders.findById(item.elderId())
                    .map(e -> e.getFamilyMember() != null ? e.getFamilyMember().getId() : null)
                    .orElse(null);
        }
        String cleanGrade = (grade == null || grade.isBlank()) ? "A" : grade;
        String elderLabel = (item.elderName() != null && !item.elderName().isBlank())
                ? item.elderName()
                : "Hồ sơ người cao tuổi";
        String title = String.format("Hoàn tiền thành công %s · %s", formatVndText(netRefundVnd), elderLabel);
        String body = String.format(
                "Phiếu %s đã hoàn tất kiểm tra thiết bị (Loại %s · %d tháng). Số tiền %s%s đã được hoàn lại theo cấu hình gói.",
                item.requestCode(),
                cleanGrade,
                Math.max(1, months),
                formatVndText(netRefundVnd),
                totalDeductedVnd > 0 ? " (đã trừ khấu hao & hư hỏng -" + formatVndText(totalDeductedVnd) + ")" : "");
        Timestamp createdTs = item.refundedAt() != null
                ? Timestamp.valueOf(item.refundedAt())
                : Timestamp.valueOf(LocalDateTime.now());
        jdbc.update("""
                INSERT INTO user_notifications (
                    id, family_member_id, elder_id, category, title, body,
                    reference_code, amount_vnd, is_read, created_at
                ) VALUES (?, ?, ?, 'PAYMENT', ?, ?, ?, ?, FALSE, ?)
                """,
                UUID.randomUUID().toString(),
                familyMemberId,
                item.elderId(),
                title,
                body,
                item.requestCode(),
                netRefundVnd,
                createdTs);
    }

    private String formatVndText(long amount) {
        return String.format(Locale.US, "%,d", Math.max(0L, amount)).replace(',', '.') + "đ";
    }

    @Override
    @Transactional
    public PackageCancelRequestView requestPackageCancellation(
            CustomUserDetails actor, CreatePackageCancelRequest request) {
        if (actor == null || (actor.role() != UserRole.FAMILY_MEMBER && actor.role() != UserRole.ELDER)) {
            throw new ForbiddenException();
        }
        ensureSchema();
        if (request == null || request.elderId() == null || request.elderId().isBlank()) {
            throw new BadRequestException("Vui lòng chọn hồ sơ người cao tuổi.");
        }
        String elderId = request.elderId().trim();
        Elder elder = elders.findById(elderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hồ sơ người cao tuổi"));

        Integer pendingCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM admin_operations WHERE record_type = 'PACKAGE_CANCEL_REQUEST' AND actor_id = ? AND status = 'PENDING_RETENTION'",
                Integer.class, elderId);
        if (pendingCount != null && pendingCount > 0) {
            throw new ConflictException("Hồ sơ này đang có yêu cầu hủy gói chờ nhân viên liên hệ xác nhận.");
        }

        List<Camera> linkedCameras = cameras.findByElder_Id(elderId, Pageable.unpaged()).getContent();
        Smartwatch linkedWatch = smartwatches.findByElder_Id(elderId).orElse(null);
        List<String> serials = new ArrayList<>();
        for (Camera cam : linkedCameras) {
            serials.add(cam.getSerialNumber());
        }
        if (linkedWatch != null) {
            serials.add(linkedWatch.getSerialNumber());
        }
        if (serials.isEmpty()) {
            throw new ConflictException("Hồ sơ này hiện chưa có gói thiết bị đang hoạt động.");
        }

        PolicyConfig cfg = loadPolicyConfig();
        PackageSnapshot pkg = resolveLatestPackage(elderId, cfg);
        String pkgCode = (request.packageCode() != null && !request.packageCode().isBlank())
                ? request.packageCode().trim().toUpperCase(Locale.ROOT)
                : (pkg.packageCode() != null && !pkg.packageCode().isBlank() ? pkg.packageCode() : "BASIC_24M");
        String pkgName = (pkg.packageName() != null && !pkg.packageName().isBlank())
                ? pkg.packageName()
                : "Gói Cơ bản 24 tháng";
        String familyId = elder.getFamilyMember() != null
                ? elder.getFamilyMember().getId()
                : (actor.role() == UserRole.FAMILY_MEMBER ? actor.id() : null);
        String contactPhone = elder.getFamilyMember() != null && elder.getFamilyMember().getPhone() != null
                ? elder.getFamilyMember().getPhone()
                : (actor.getUsername() != null ? actor.getUsername() : elder.getPhone());

        String id = UUID.randomUUID().toString();
        String reqCode = "HUY-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        String customerReason = (request.customerReason() != null && !request.customerReason().isBlank())
                ? request.customerReason().trim()
                : "Khách hàng gửi yêu cầu hủy gói 24 tháng từ ứng dụng";

        jdbc.update("""
                INSERT INTO admin_operations (
                    id, record_type, title, status, actor_id, actor_role, payload_json
                ) VALUES (
                    ?, 'PACKAGE_CANCEL_REQUEST', ?, 'PENDING_RETENTION', ?, 'ELDER',
                    JSON_OBJECT(
                        'requestCode', ?,
                        'elderId', ?,
                        'elderName', ?,
                        'familyMemberId', ?,
                        'contactPhone', ?,
                        'packageCode', ?,
                        'packageName', ?,
                        'deviceSerials', ?,
                        'customerReason', ?,
                        'staffNote', NULL,
                        'handledBy', NULL,
                        'handledAt', NULL
                    )
                )
                """,
                id,
                reqCode,
                elderId,
                reqCode,
                elderId,
                elder.getFullName(),
                familyId,
                contactPhone,
                pkgCode,
                pkgName,
                String.join(", ", serials),
                customerReason);

        insertSimpleUserNotification(
                familyId,
                elderId,
                reqCode,
                "Đã tiếp nhận yêu cầu hủy gói 24 tháng · " + elder.getFullName(),
                String.format(
                        "Yêu cầu %s đã được ghi nhận. Nhân viên CareNest sẽ gọi điện trao đổi qua SĐT %s trước khi xác nhận hủy gói.",
                        reqCode,
                        contactPhone != null ? contactPhone : "đăng ký"));

        return queryCancelRequests("AND id = ?", id).getFirst();
    }

    @Override
    public List<PackageCancelRequestView> listMyPackageCancelRequests(CustomUserDetails actor) {
        if (actor == null || (actor.role() != UserRole.FAMILY_MEMBER && actor.role() != UserRole.ELDER)) {
            throw new ForbiddenException();
        }
        ensureSchema();
        if (actor.role() == UserRole.FAMILY_MEMBER) {
            return queryCancelRequests("""
                    AND (
                        JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.familyMemberId')) = ?
                        OR actor_id IN (SELECT id FROM elders WHERE family_member_id = ?)
                        OR actor_id IN (SELECT elder_id FROM elder_guardians WHERE family_member_id = ?)
                    )
                    """, actor.id(), actor.id(), actor.id());
        }
        return queryCancelRequests("AND actor_id = ?", actor.id());
    }

    @Override
    public List<PackageCancelRequestView> listAllPackageCancelRequests(CustomUserDetails actor) {
        requireStaffOrManagerOrAdmin(actor);
        ensureSchema();
        return queryCancelRequests("");
    }

    @Override
    @Transactional
    public PackageCancelRequestView resolvePackageCancelRequest(
            CustomUserDetails actor, String id, ResolvePackageCancelRequest request) {
        requireStaffOrManagerOrAdmin(actor);
        ensureSchema();
        List<PackageCancelRequestView> rows = queryCancelRequests("AND id = ?", id);
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Không tìm thấy yêu cầu hủy gói.");
        }
        PackageCancelRequestView existing = rows.getFirst();
        if (!"PENDING_RETENTION".equals(existing.status())) {
            throw new ConflictException("Yêu cầu hủy gói này đã được xử lý trước đó.");
        }

        String outcome = request == null || request.outcome() == null
                ? ""
                : request.outcome().trim().toUpperCase(Locale.ROOT);
        if (!"RETAINED".equals(outcome) && !"APPROVE_CANCEL".equals(outcome)) {
            throw new BadRequestException("Kết quả xử lý phải là RETAINED hoặc APPROVE_CANCEL.");
        }

        String handler = actor.fullName() != null && !actor.fullName().isBlank()
                ? actor.fullName()
                : actor.getUsername();
        String staffNote = request != null && request.staffNote() != null && !request.staffNote().isBlank()
                ? request.staffNote().trim()
                : ("RETAINED".equals(outcome)
                        ? "Nhân viên đã gọi điện thuyết phục thành công, khách đồng ý giữ gói 24 tháng."
                        : "Nhân viên đã gọi điện trao đổi nhưng khách không đồng ý giữ gói, chấp nhận hủy gói.");
        String nextStatus = "RETAINED".equals(outcome) ? "RETAINED" : "APPROVED_CANCEL";
        LocalDateTime now = LocalDateTime.now();

        jdbc.update("""
                UPDATE admin_operations
                SET status = ?,
                    payload_json = JSON_SET(
                        payload_json,
                        '$.staffNote', ?,
                        '$.handledBy', ?,
                        '$.handledAt', ?
                    )
                WHERE id = ? AND record_type = 'PACKAGE_CANCEL_REQUEST'
                """,
                nextStatus,
                staffNote,
                handler,
                now.toString(),
                id);

        if ("APPROVE_CANCEL".equals(outcome)) {
            List<Camera> linkedCameras = cameras.findByElder_Id(existing.elderId(), Pageable.unpaged()).getContent();
            Smartwatch linkedWatch = smartwatches.findByElder_Id(existing.elderId()).orElse(null);
            List<String> camSerials = new ArrayList<>();
            for (Camera cam : linkedCameras) {
                camSerials.add(cam.getSerialNumber());
                markInventoryMaintenance(cam.getSerialNumber());
                cameras.delete(cam);
            }
            String watchSerial = null;
            if (linkedWatch != null) {
                watchSerial = linkedWatch.getSerialNumber();
                markInventoryMaintenance(watchSerial);
                smartwatches.delete(linkedWatch);
            }
            if (!camSerials.isEmpty() || watchSerial != null) {
                createReturnFromCancellation(
                        existing.familyMemberId(),
                        existing.elderId(),
                        existing.elderName(),
                        camSerials,
                        watchSerial,
                        null,
                        null);
            }
            insertSimpleUserNotification(
                    existing.familyMemberId(),
                    existing.elderId(),
                    existing.requestCode() + "-OK",
                    "Yêu cầu hủy gói 24 tháng đã được duyệt · " + existing.elderName(),
                    String.format(
                            "Sau cuộc gọi trao đổi từ nhân viên (%s), yêu cầu %s đã được chấp nhận hủy. Bộ phận kỹ thuật sẽ tiến hành kiểm tra thu hồi thiết bị.",
                            handler, existing.requestCode()));
        } else {
            insertSimpleUserNotification(
                    existing.familyMemberId(),
                    existing.elderId(),
                    existing.requestCode() + "-KEEP",
                    "Tiếp tục duy trì gói 24 tháng · " + existing.elderName(),
                    String.format(
                            "Cảm ơn quý khách đã tiếp tục đồng hành cùng CareNest sau cuộc trao đổi với nhân viên (%s). Gói 24 tháng và thiết bị vẫn hoạt động bình thường.",
                            handler));
        }

        return queryCancelRequests("AND id = ?", id).getFirst();
    }

    private List<PackageCancelRequestView> queryCancelRequests(String extraAndClause, Object... args) {
        String sql = """
                SELECT id,
                       title AS request_code,
                       actor_id AS elder_id,
                       JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.elderName')) AS elder_name,
                       NULLIF(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.familyMemberId')), 'null') AS family_member_id,
                       NULLIF(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.contactPhone')), 'null') AS contact_phone,
                       JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.packageCode')) AS package_code,
                       NULLIF(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.packageName')), 'null') AS package_name,
                       NULLIF(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.deviceSerials')), 'null') AS device_serials,
                       NULLIF(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.customerReason')), 'null') AS customer_reason,
                       status,
                       NULLIF(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.staffNote')), 'null') AS staff_note,
                       NULLIF(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.handledBy')), 'null') AS handled_by,
                       NULLIF(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.handledAt')), 'null') AS handled_at,
                       created_at
                FROM admin_operations
                WHERE record_type = 'PACKAGE_CANCEL_REQUEST'
                """ + " " + extraAndClause + " ORDER BY CASE WHEN status = 'PENDING_RETENTION' THEN 0 ELSE 1 END, created_at DESC";
        return jdbc.query(sql, (rs, rowNum) -> {
            String handledRaw = rs.getString("handled_at");
            LocalDateTime handledAt = null;
            if (handledRaw != null && !handledRaw.isBlank()) {
                try {
                    handledAt = LocalDateTime.parse(handledRaw.replace(" ", "T"));
                } catch (Exception ignored) {
                    handledAt = null;
                }
            }
            Timestamp createdTs = rs.getTimestamp("created_at");
            return new PackageCancelRequestView(
                    rs.getString("id"),
                    rs.getString("request_code"),
                    rs.getString("elder_id"),
                    rs.getString("elder_name"),
                    rs.getString("family_member_id"),
                    rs.getString("contact_phone"),
                    rs.getString("package_code"),
                    rs.getString("package_name"),
                    rs.getString("device_serials"),
                    rs.getString("customer_reason"),
                    rs.getString("status"),
                    rs.getString("staff_note"),
                    rs.getString("handled_by"),
                    handledAt,
                    createdTs == null ? null : createdTs.toLocalDateTime());
        }, args);
    }

    private void insertSimpleUserNotification(
            String familyMemberId, String elderId, String referenceCode, String title, String body) {
        jdbc.update("""
                INSERT INTO user_notifications (
                    id, family_member_id, elder_id, category, title, body,
                    reference_code, amount_vnd, is_read, created_at
                ) VALUES (?, ?, ?, 'PAYMENT', ?, ?, ?, 0, FALSE, NOW())
                """,
                UUID.randomUUID().toString(),
                familyMemberId,
                elderId,
                title,
                body,
                referenceCode);
    }

    private void requireStaffOrManagerOrAdmin(CustomUserDetails actor) {
        if (actor == null
                || (actor.role() != UserRole.STAFF
                        && actor.role() != UserRole.MANAGER
                        && actor.role() != UserRole.ADMIN)) {
            throw new ForbiddenException();
        }
    }

    private void syncRefundTransaction(
            ReturnInspectionView item,
            DepreciationPreviewResponse calc,
            int months,
            String grade,
            int missingAcc,
            PolicyConfig cfg,
            boolean markRefunded) {
        String status = markRefunded ? "REFUNDED" : "PENDING";
        String title = String.format(
                "%s (%d tháng · Loại %s%s)",
                markRefunded ? "Hoàn trả thiết bị theo cấu hình gói" : "Chờ hoàn tiền sau kiểm định",
                months,
                grade,
                missingAcc > 0 ? " · Thiếu " + missingAcc + " PK" : "");
        String note = String.format(
                "Còn %.1f%% · Trừ hư hỏng %d%% (-%dđ) · Thiếu %d phụ kiện (-%dđ)",
                calc.remainingRatePercent(),
                calc.damageDeductionPercent(),
                calc.damageDeductionVnd(),
                missingAcc,
                calc.accessoryDeductionVnd());

        if (item.financialTransactionId() != null && !item.financialTransactionId().isBlank()) {
            int updated = jdbc.update("""
                    UPDATE financial_transactions
                    SET title = ?,
                        gross_amount_vnd = ?,
                        depreciation_amount_vnd = ?,
                        damage_deduction_vnd = ?,
                        accessory_deduction_vnd = ?,
                        upgrade_fund_vnd = ?,
                        net_amount_vnd = ?,
                        months_used = ?,
                        condition_grade = ?,
                        missing_accessories = ?,
                        status = ?,
                        note = ?
                    WHERE id = ?
                    """,
                    title,
                    calc.devicePriceVnd(),
                    calc.depreciationVnd(),
                    calc.damageDeductionVnd(),
                    calc.accessoryDeductionVnd(),
                    cfg.trialReturnFundShareVnd(),
                    calc.netRefundVnd(),
                    months,
                    grade,
                    missingAcc,
                    status,
                    note,
                    item.financialTransactionId());
            if (updated > 0) {
                return;
            }
        }

        String txId = UUID.randomUUID().toString();
        String txCode = "RET-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        jdbc.update("""
                INSERT INTO financial_transactions (
                    id, transaction_code, family_member_id, elder_id, elder_name,
                    category, direction, package_code, title,
                    gross_amount_vnd, depreciation_amount_vnd, damage_deduction_vnd,
                    accessory_deduction_vnd, upgrade_fund_vnd, net_amount_vnd,
                    months_used, condition_grade, missing_accessories,
                    status, payment_method, note
                ) VALUES (?, ?, ?, ?, ?, 'TRIAL_RETURN_REFUND', 'REFUND', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'BANK_REFUND', ?)
                """,
                txId,
                txCode,
                item.familyMemberId(),
                item.elderId(),
                item.elderName(),
                item.packageCode(),
                title,
                calc.devicePriceVnd(),
                calc.depreciationVnd(),
                calc.damageDeductionVnd(),
                calc.accessoryDeductionVnd(),
                cfg.trialReturnFundShareVnd(),
                calc.netRefundVnd(),
                months,
                grade,
                missingAcc,
                status,
                note);
        jdbc.update("UPDATE device_return_inspections SET financial_transaction_id = ? WHERE id = ?",
                txId, item.id());
    }

    private void markInventoryMaintenance(String serial) {
        if (serial == null || serial.isBlank()) {
            return;
        }
        inventoryRepository.findFirstBySerialNumberIgnoreCase(serial.trim())
                .or(() -> inventoryRepository.findBySerialNumber(serial.trim()))
                .ifPresent(item -> {
                    item.setInventoryStatus(DeviceInventoryStatus.MAINTENANCE);
                    item.setAssignedElder(null);
                    item.setAssignedAt(null);
                    inventoryRepository.save(item);
                });
    }

    private void applyInventoryOutcome(String returnedSerials, String grade) {
        if (returnedSerials == null || returnedSerials.isBlank()) {
            return;
        }
        DeviceInventoryStatus nextInvStatus = ("C".equals(grade) || "LOST".equals(grade))
                ? DeviceInventoryStatus.MAINTENANCE
                : DeviceInventoryStatus.IN_STOCK;
        for (String raw : returnedSerials.split(",")) {
            String serial = raw.trim();
            if (serial.isEmpty()) {
                continue;
            }
            inventoryRepository.findFirstBySerialNumberIgnoreCase(serial)
                    .or(() -> inventoryRepository.findBySerialNumber(serial))
                    .ifPresent(item -> {
                        item.setInventoryStatus(nextInvStatus);
                        item.setAssignedElder(null);
                        item.setAssignedAt(null);
                        inventoryRepository.save(item);
                    });
        }
    }

    private PackageSnapshot resolveLatestPackage(String elderId, PolicyConfig cfg) {
        try {
            List<PackageSnapshot> rows = jdbc.query("""
                    SELECT package_code, title, created_at
                    FROM financial_transactions
                    WHERE elder_id = ? AND category = 'DEVICE_PACKAGE' AND status = 'COMPLETED'
                    ORDER BY created_at DESC
                    LIMIT 1
                    """, (rs, rowNum) -> {
                Timestamp ts = rs.getTimestamp("created_at");
                return new PackageSnapshot(
                        rs.getString("package_code"),
                        rs.getString("title"),
                        cfg.devicePriceVnd(),
                        ts == null ? null : ts.toLocalDateTime());
            }, elderId);
            if (!rows.isEmpty()) {
                return rows.getFirst();
            }
        } catch (Exception ignored) {
            // Fall back to camera/inventory timestamps
        }
        LocalDateTime fallbackStart = resolveEarliestLinkedTimestamp(elderId);
        return new PackageSnapshot("TRIAL_3M", "Gói thiết bị CareNest", cfg.devicePriceVnd(), fallbackStart);
    }

    private LocalDateTime resolveEarliestLinkedTimestamp(String elderId) {
        try {
            Timestamp ts = jdbc.queryForObject("""
                    SELECT LEAST(
                        COALESCE((SELECT MIN(installed_at) FROM cameras WHERE elder_id = ?), NOW()),
                        COALESCE((SELECT MIN(assigned_at) FROM device_inventory WHERE assigned_elder_id = ?), NOW())
                    )
                    """, Timestamp.class, elderId, elderId);
            return ts == null ? LocalDateTime.now() : ts.toLocalDateTime();
        } catch (Exception ignored) {
            return LocalDateTime.now();
        }
    }

    private int computeMonthsUsed(LocalDateTime startedAt) {
        if (startedAt == null) {
            return 1;
        }
        long elapsedDays = Math.max(0L, java.time.temporal.ChronoUnit.DAYS.between(startedAt, LocalDateTime.now()));
        if (elapsedDays == 0L) {
            return 1;
        }
        return Math.max(1, Math.min(24, (int) ((elapsedDays + 29L) / 30L)));
    }

    private int resolveCycleMonths(String packageCode, PolicyConfig cfg) {
        if (packageCode != null && packageCode.toUpperCase(Locale.ROOT).contains("24M")) {
            return 24;
        }
        return Math.max(1, cfg.trialMonths());
    }

    private record PackageSnapshot(
            String packageCode, String packageName, long devicePriceVnd, LocalDateTime startedAt) {}

    private PolicyConfig loadPolicyConfig() {
        if (policyService != null) {
            PolicyResponse res = policyService.getPolicy();
            if (res != null && res.policy() != null) {
                return res.policy();
            }
        }
        return new PolicyConfig(
                6_000_000L, 500_000L, 3, 70, 20, 400_000L,
                0, 5, 50, 150_000L, 100, LocalDateTime.now());
    }

    private DepreciationPreviewResponse calculateWithPolicy(
            PolicyConfig cfg, long devicePrice, int monthsUsed, String grade, int missingAccessories) {
        if (policyService != null) {
            DepreciationPreviewResponse preview = policyService.previewDepreciation(
                    new PackagePolicyAndRevenueService.DepreciationPreviewRequest(
                            devicePrice, monthsUsed, grade, missingAccessories));
            if (preview != null) {
                return preview;
            }
        }
        double rate = Math.max(0.01, Math.min(1.0, cfg.refundRatePercent() / 100.0));
        int trialMonths = Math.max(1, cfg.trialMonths());
        double factor = Math.pow(rate, monthsUsed / (double) trialMonths);
        long baseRemaining = Math.round(devicePrice * factor);
        long depreciation = Math.max(0L, devicePrice - baseRemaining);
        int damagePct = switch (grade) {
            case "B" -> cfg.gradeBDeductionPercent();
            case "C" -> cfg.gradeCDeductionPercent();
            case "LOST" -> cfg.lostDeviceDeductionPercent();
            default -> cfg.gradeADeductionPercent();
        };
        long damageDeduction = Math.round(devicePrice * (damagePct / 100.0));
        long accessoryDeduction = Math.max(0L, missingAccessories * cfg.missingAccessoryFeeVnd());
        long netRefund = Math.max(0L, baseRemaining - damageDeduction - accessoryDeduction);
        return new DepreciationPreviewResponse(
                devicePrice, monthsUsed, trialMonths, cfg.refundRatePercent(),
                Math.round(factor * 1000.0) / 10.0, baseRemaining, depreciation,
                grade, damagePct, damageDeduction, missingAccessories, accessoryDeduction, netRefund);
    }

    private ReturnInspectionView findInspectionOrThrow(String id) {
        List<ReturnInspectionView> rows = queryInspections("WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Không tìm thấy phiếu kiểm tra tình trạng thiết bị");
        }
        return rows.getFirst();
    }

    private List<ReturnInspectionView> queryInspections(String whereClause, Object... args) {
        String sql = """
                SELECT id, request_code, elder_id, elder_name, family_member_id,
                       package_code, package_name, device_price_vnd,
                       expected_camera_count, expected_watch_count, expected_total_devices,
                       received_camera_count, received_watch_count, quantity_complete,
                       returned_serials, return_reason, months_used, condition_grade, missing_accessories,
                       remaining_rate_percent, base_remaining_vnd, depreciation_vnd,
                       damage_deduction_percent, damage_deduction_vnd, accessory_deduction_vnd, net_refund_vnd,
                       status, inspection_note, financial_transaction_id, inspected_by,
                       inspected_at, refunded_at, created_at
                FROM device_return_inspections
                """ + " " + whereClause + " ORDER BY created_at DESC";
        return jdbc.query(sql, (rs, rowNum) -> {
            int recCam = rs.getInt("received_camera_count");
            int recWatch = rs.getInt("received_watch_count");
            Timestamp inspTs = rs.getTimestamp("inspected_at");
            Timestamp refTs = rs.getTimestamp("refunded_at");
            Timestamp createdTs = rs.getTimestamp("created_at");
            return new ReturnInspectionView(
                    rs.getString("id"),
                    rs.getString("request_code"),
                    rs.getString("elder_id"),
                    rs.getString("elder_name"),
                    rs.getString("family_member_id"),
                    rs.getString("package_code"),
                    rs.getString("package_name"),
                    rs.getLong("device_price_vnd"),
                    rs.getInt("expected_camera_count"),
                    rs.getInt("expected_watch_count"),
                    rs.getInt("expected_total_devices"),
                    recCam,
                    recWatch,
                    recCam + recWatch,
                    rs.getBoolean("quantity_complete"),
                    rs.getString("returned_serials"),
                    rs.getString("return_reason"),
                    rs.getInt("months_used"),
                    rs.getString("condition_grade"),
                    rs.getInt("missing_accessories"),
                    rs.getDouble("remaining_rate_percent"),
                    rs.getLong("base_remaining_vnd"),
                    rs.getLong("depreciation_vnd"),
                    rs.getInt("damage_deduction_percent"),
                    rs.getLong("damage_deduction_vnd"),
                    rs.getLong("accessory_deduction_vnd"),
                    rs.getLong("net_refund_vnd"),
                    rs.getString("status"),
                    rs.getString("inspection_note"),
                    rs.getString("financial_transaction_id"),
                    rs.getString("inspected_by"),
                    inspTs == null ? null : inspTs.toLocalDateTime(),
                    refTs == null ? null : refTs.toLocalDateTime(),
                    createdTs == null ? null : createdTs.toLocalDateTime());
        }, args);
    }

    private String normalizeReason(String raw, int monthsUsed, int trialMonths) {
        if (raw != null && !raw.isBlank()) {
            String upper = raw.trim().toUpperCase(Locale.ROOT);
            if ("EARLY_CANCEL".equals(upper) || "END_OF_CYCLE".equals(upper)) {
                return upper;
            }
        }
        return monthsUsed < trialMonths ? "EARLY_CANCEL" : "END_OF_CYCLE";
    }

    private String normalizeGrade(String raw) {
        if (raw == null) return "A";
        String g = raw.trim().toUpperCase(Locale.ROOT);
        return switch (g) {
            case "B", "C", "LOST" -> g;
            default -> "A";
        };
    }

    private void requireManagerOrAdmin(CustomUserDetails actor) {
        if (actor == null || (actor.role() != UserRole.MANAGER && actor.role() != UserRole.ADMIN)) {
            throw new ForbiddenException();
        }
    }
}
