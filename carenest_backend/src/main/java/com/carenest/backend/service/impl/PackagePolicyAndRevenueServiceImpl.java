package com.carenest.backend.service.impl;

import com.carenest.backend.entity.Elder;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.PackagePolicyAndRevenueService;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PackagePolicyAndRevenueServiceImpl implements PackagePolicyAndRevenueService {
    private static final List<Integer> DEPRECIATION_MONTHS = List.of(1, 2, 3, 4, 6, 9, 12, 18, 24);
    private static final List<String> VALID_STATUSES = List.of("PENDING", "COMPLETED", "REFUNDED", "CANCELLED");

    private final JdbcTemplate jdbc;
    private final ElderRepository elders;
    private final AtomicBoolean schemaReady = new AtomicBoolean(false);

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.carenest.backend.service.CaregiverWalletService walletService;

    private void ensureSchema() {
        if (schemaReady.get()) {
            return;
        }
        synchronized (schemaReady) {
            if (schemaReady.get()) {
                return;
            }
            jdbc.update("""
                    INSERT INTO system_configs (id, config_group, config_key, payload_json, is_active)
                    VALUES (UUID(), 'PACKAGE_POLICY', 'DEFAULT',
                            JSON_OBJECT(
                                'devicePriceVnd', 6000000,
                                'monthlyFeeVnd', 500000,
                                'trialMonths', 3,
                                'refundRatePercent', 70,
                                'upgradeFundRatePercent', 20,
                                'trialReturnFundShareVnd', 400000,
                                'gradeADeductionPercent', 0,
                                'gradeBDeductionPercent', 5,
                                'gradeCDeductionPercent', 50,
                                'missingAccessoryFeeVnd', 150000,
                                'lostDeviceDeductionPercent', 100
                            ), TRUE)
                    ON DUPLICATE KEY UPDATE config_key = config_key
                    """);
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
                        caregiver_id CHAR(36) NULL,
                        caregiver_name VARCHAR(120) NULL,
                        service_request_id CHAR(36) NULL,
                        platform_fee_vnd BIGINT NOT NULL DEFAULT 0,
                        caregiver_net_vnd BIGINT NOT NULL DEFAULT 0,
                        note VARCHAR(500) NULL,
                        created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                        updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                        KEY ix_fin_tx_family (family_member_id, created_at),
                        KEY ix_fin_tx_elder (elder_id, created_at),
                        KEY ix_fin_tx_caregiver (caregiver_id, created_at),
                        KEY ix_fin_tx_request (service_request_id),
                        KEY ix_fin_tx_status (status, created_at)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                    """);
            ensureFinancialColumn("caregiver_id", "CHAR(36) NULL");
            ensureFinancialColumn("caregiver_name", "VARCHAR(120) NULL");
            ensureFinancialColumn("service_request_id", "CHAR(36) NULL");
            ensureFinancialColumn("platform_fee_vnd", "BIGINT NOT NULL DEFAULT 0");
            ensureFinancialColumn("caregiver_net_vnd", "BIGINT NOT NULL DEFAULT 0");
            schemaReady.set(true);
        }
    }

    private void ensureFinancialColumn(String columnName, String definition) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'financial_transactions' AND COLUMN_NAME = ?",
                Integer.class, columnName);
        if (count != null && count == 0) {
            jdbc.execute("ALTER TABLE financial_transactions ADD COLUMN " + columnName + " " + definition);
        }
    }

    @Override
    public PolicyResponse getPolicy() {
        ensureSchema();
        PolicyConfig cfg = loadPolicy();
        return new PolicyResponse(cfg, buildSchedule(cfg));
    }

    @Override
    @Transactional
    public PolicyResponse updatePolicy(CustomUserDetails actor, PolicyConfig input) {
        if (actor == null || actor.role() != UserRole.ADMIN) {
            throw new ForbiddenException();
        }
        ensureSchema();
        int trialMonths = Math.max(1, Math.min(24, input.trialMonths()));
        int refundRate = Math.max(1, Math.min(100, input.refundRatePercent()));
        int upgradeRate = Math.max(0, Math.min(50, input.upgradeFundRatePercent()));
        long devicePrice = Math.max(0L, input.devicePriceVnd());
        long monthlyFee = Math.max(0L, input.monthlyFeeVnd());
        long trialReturnFund = Math.max(0L, input.trialReturnFundShareVnd());
        int gradeA = Math.max(0, Math.min(100, input.gradeADeductionPercent()));
        int gradeB = Math.max(0, Math.min(100, input.gradeBDeductionPercent()));
        int gradeC = Math.max(0, Math.min(100, input.gradeCDeductionPercent()));
        long accessoryFee = Math.max(0L, input.missingAccessoryFeeVnd());
        int lostPct = Math.max(0, Math.min(100, input.lostDeviceDeductionPercent()));

        jdbc.update("""
                UPDATE system_configs
                SET payload_json = JSON_OBJECT(
                        'devicePriceVnd', ?,
                        'monthlyFeeVnd', ?,
                        'trialMonths', ?,
                        'refundRatePercent', ?,
                        'upgradeFundRatePercent', ?,
                        'trialReturnFundShareVnd', ?,
                        'gradeADeductionPercent', ?,
                        'gradeBDeductionPercent', ?,
                        'gradeCDeductionPercent', ?,
                        'missingAccessoryFeeVnd', ?,
                        'lostDeviceDeductionPercent', ?
                    ),
                    updated_at = CURRENT_TIMESTAMP
                WHERE config_group = 'PACKAGE_POLICY' AND config_key = 'DEFAULT'
                """,
                devicePrice, monthlyFee, trialMonths, refundRate, upgradeRate, trialReturnFund,
                gradeA, gradeB, gradeC, accessoryFee, lostPct);

        PolicyConfig updated = loadPolicy();
        return new PolicyResponse(updated, buildSchedule(updated));
    }

    @Override
    public DepreciationPreviewResponse previewDepreciation(DepreciationPreviewRequest request) {
        ensureSchema();
        PolicyConfig cfg = loadPolicy();
        long devicePrice = request.devicePriceVnd() != null && request.devicePriceVnd() >= 0
                ? request.devicePriceVnd()
                : cfg.devicePriceVnd();
        int monthsUsed = request.monthsUsed() != null && request.monthsUsed() >= 0
                ? request.monthsUsed()
                : cfg.trialMonths();
        String grade = normalizeGrade(request.conditionGrade());
        int missingAccessories = request.missingAccessories() != null && request.missingAccessories() > 0
                ? request.missingAccessories()
                : 0;

        return calculateDepreciation(cfg, devicePrice, monthsUsed, grade, missingAccessories);
    }

    @Override
    @Transactional
    public void recordPackagePurchase(String familyMemberId, String elderId, String elderName,
            String packageName, String packageCode, Long amountPaidVnd, int camCount, boolean withWatch) {
        ensureSchema();
        PolicyConfig cfg = loadPolicy();
        String title = (packageName != null && !packageName.isBlank())
                ? packageName.trim()
                : "Đăng ký gói Smartwatch AI";
        String resolvedCode = (packageCode != null && !packageCode.isBlank())
                ? packageCode.trim().toUpperCase(Locale.ROOT)
                : (title.toLowerCase(Locale.ROOT).contains("dùng thử") || title.toLowerCase(Locale.ROOT).contains("trial")
                        ? "TRIAL_3M"
                        : "BASIC_24M");
        boolean isTrial = "TRIAL_3M".equals(resolvedCode);
        long gross = (amountPaidVnd != null && amountPaidVnd > 0)
                ? amountPaidVnd
                : (cfg.devicePriceVnd() + (isTrial ? 0L : cfg.monthlyFeeVnd()));
        long upgradeFund = isTrial
                ? 0L
                : Math.round(cfg.monthlyFeeVnd() * (cfg.upgradeFundRatePercent() / 100.0));
        String txCode = "PKG-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);

        jdbc.update("""
                INSERT INTO financial_transactions (
                    id, transaction_code, family_member_id, elder_id, elder_name,
                    category, direction, package_code, title,
                    gross_amount_vnd, depreciation_amount_vnd, damage_deduction_vnd,
                    accessory_deduction_vnd, upgrade_fund_vnd, net_amount_vnd,
                    months_used, condition_grade, missing_accessories,
                    status, payment_method, note
                ) VALUES (?, ?, ?, ?, ?, 'DEVICE_PACKAGE', 'INFLOW', ?, ?, ?, 0, 0, 0, ?, ?, 1, 'A', 0, 'COMPLETED', 'QR_TRANSFER', ?)
                """,
                UUID.randomUUID().toString(),
                txCode,
                familyMemberId,
                elderId,
                elderName,
                resolvedCode,
                title,
                gross,
                upgradeFund,
                gross,
                "Thanh toán QR & cấp phát thiết bị trực tiếp vào hồ sơ");
    }

    @Override
    @Transactional
    public void recordPackageCancellation(String familyMemberId, String elderId, String elderName,
            int monthsUsed, String conditionGrade, int missingAccessories) {
        ensureSchema();
        PolicyConfig cfg = loadPolicy();
        DepreciationPreviewResponse calc = calculateDepreciation(
                cfg, cfg.devicePriceVnd(), Math.max(1, monthsUsed),
                normalizeGrade(conditionGrade), Math.max(0, missingAccessories));

        String txCode = "RET-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        String title = String.format("Hoàn trả thiết bị sau %d tháng (Loại %s)", calc.monthsUsed(), calc.conditionGrade());

        jdbc.update("""
                INSERT INTO financial_transactions (
                    id, transaction_code, family_member_id, elder_id, elder_name,
                    category, direction, package_code, title,
                    gross_amount_vnd, depreciation_amount_vnd, damage_deduction_vnd,
                    accessory_deduction_vnd, upgrade_fund_vnd, net_amount_vnd,
                    months_used, condition_grade, missing_accessories,
                    status, payment_method, note
                ) VALUES (?, ?, ?, ?, ?, 'TRIAL_RETURN_REFUND', 'REFUND', 'TRIAL_3M', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'REFUNDED', 'BANK_REFUND', ?)
                """,
                UUID.randomUUID().toString(),
                txCode,
                familyMemberId,
                elderId,
                elderName,
                title,
                calc.devicePriceVnd(),
                calc.depreciationVnd(),
                calc.damageDeductionVnd(),
                calc.accessoryDeductionVnd(),
                cfg.trialReturnFundShareVnd(),
                calc.netRefundVnd(),
                calc.monthsUsed(),
                calc.conditionGrade(),
                calc.missingAccessories(),
                String.format("Khấu hao %.1f%% · Giữ lại %d%% giá trị thiết bị",
                        100.0 - calc.remainingRatePercent(), Math.round(calc.remainingRatePercent())));
    }

    @Override
    public List<FinancialTransactionView> getMyTransactions(CustomUserDetails actor) {
        if (actor == null || (actor.role() != UserRole.FAMILY_MEMBER && actor.role() != UserRole.ELDER)) {
            throw new ForbiddenException();
        }
        ensureSchema();
        List<FinancialTransactionView> result = new ArrayList<>();

        if (actor.role() == UserRole.FAMILY_MEMBER) {
            result.addAll(queryFinancialTransactions(
                    """
                    WHERE family_member_id = ?
                       OR elder_id IN (SELECT id FROM elders WHERE family_member_id = ?)
                       OR elder_id IN (SELECT elder_id FROM elder_guardians WHERE family_member_id = ?)
                    """,
                    actor.id(), actor.id(), actor.id()));
        } else {
            result.addAll(queryFinancialTransactions("WHERE elder_id = ?", actor.id()));
        }

        result.sort(Comparator.comparing(FinancialTransactionView::createdAt,
                Comparator.nullsLast(Comparator.reverseOrder())));
        return result.stream()
                .map(tx -> "PAY_LATER_CAREGIVER".equals(tx.paymentMethod()) && "CARE_BOOKING".equals(tx.category())
                        ? new FinancialTransactionView(
                                tx.id(), tx.transactionCode(), tx.source(), tx.familyMemberId(),
                                tx.elderId(), tx.elderName(), tx.category(), tx.direction(), tx.packageCode(),
                                tx.title().replace("Trừ hoa hồng (Thanh toán sau): ", "Thanh toán trực tiếp Caregiver: "),
                                tx.grossAmountVnd(), tx.depreciationAmountVnd(), tx.damageDeductionVnd(),
                                tx.accessoryDeductionVnd(), tx.upgradeFundVnd(), tx.grossAmountVnd(),
                                tx.monthsUsed(), tx.conditionGrade(), tx.missingAccessories(), tx.status(),
                                tx.paymentMethod(), tx.note(), tx.createdAt(), tx.caregiverId(),
                                tx.caregiverName(), tx.serviceRequestId(), tx.platformFeeVnd(), tx.caregiverNetVnd())
                        : tx)
                .toList();
    }

    @Override
    public RevenueSummaryResponse getManagerRevenue(CustomUserDetails actor) {
        if (actor == null || (actor.role() != UserRole.MANAGER && actor.role() != UserRole.ADMIN)) {
            throw new ForbiddenException();
        }
        ensureSchema();
        List<FinancialTransactionView> all = new ArrayList<>();
        all.addAll(queryFinancialTransactions("WHERE category <> 'BOOKING_PAYMENT'"));
        all.sort(Comparator.comparing(FinancialTransactionView::createdAt,
                Comparator.nullsLast(Comparator.reverseOrder())));

        long totalGross = 0;
        long totalRefunds = 0;
        long totalOperatingOutflow = 0;
        long pendingInflow = 0;
        long pendingOutflow = 0;
        long totalUpgradeFund = 0;
        long totalDepreciation = 0;
        int completed = 0;
        int pending = 0;
        int refunded = 0;

        for (FinancialTransactionView tx : all) {
            if ("COMPLETED".equals(tx.status())) {
                completed++;
                if ("INFLOW".equals(tx.direction())) {
                    totalGross += tx.netAmountVnd();
                    totalUpgradeFund += tx.upgradeFundVnd();
                } else if ("OUTFLOW".equals(tx.direction())) {
                    totalOperatingOutflow += tx.netAmountVnd();
                }
            } else if ("PENDING".equals(tx.status())) {
                pending++;
                if ("INFLOW".equals(tx.direction())) {
                    pendingInflow += tx.netAmountVnd();
                } else {
                    pendingOutflow += tx.netAmountVnd();
                }
            } else if ("REFUNDED".equals(tx.status())) {
                refunded++;
                totalRefunds += tx.netAmountVnd();
                totalDepreciation += tx.depreciationAmountVnd() + tx.damageDeductionVnd() + tx.accessoryDeductionVnd();
                totalUpgradeFund += tx.upgradeFundVnd();
            }
        }

        long totalOutflow = totalRefunds + totalOperatingOutflow;
        long netRevenue = totalGross - totalOutflow;
        long heldWallets = walletService != null ? walletService.sumHeldCaregiverWallets() : 0L;
        return new RevenueSummaryResponse(
                totalGross,
                totalRefunds,
                totalOperatingOutflow,
                totalOutflow,
                netRevenue,
                pendingInflow,
                pendingOutflow,
                totalUpgradeFund,
                totalDepreciation,
                all.size(),
                completed,
                pending,
                refunded,
                heldWallets,
                all);
    }

    @Override
    @Transactional
    public FinancialTransactionView createManagerTransaction(CustomUserDetails actor, CreateTransactionRequest req) {
        if (actor == null || (actor.role() != UserRole.MANAGER && actor.role() != UserRole.ADMIN)) {
            throw new ForbiddenException();
        }
        ensureSchema();
        if (req.title() == null || req.title().isBlank()) {
            throw new BadRequestException("Vui lòng nhập tiêu đề giao dịch");
        }
        Elder elder = null;
        if (req.elderId() != null && !req.elderId().isBlank()) {
            elder = elders.findById(req.elderId().trim())
                    .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hồ sơ người cao tuổi"));
        }

        String category = (req.category() == null || req.category().isBlank())
                ? "DEVICE_PACKAGE"
                : req.category().trim().toUpperCase(Locale.ROOT);
        boolean defaultOutflowCategory = "SUPPLIER_PURCHASE".equals(category)
                || "CAREGIVER_PAYOUT".equals(category)
                || "OPERATIONAL_EXPENSE".equals(category);
        String direction = (req.direction() == null || req.direction().isBlank())
                ? ("TRIAL_RETURN_REFUND".equals(category)
                        ? "REFUND"
                        : defaultOutflowCategory ? "OUTFLOW" : "INFLOW")
                : req.direction().trim().toUpperCase(Locale.ROOT);
        String status = (req.status() == null || req.status().isBlank())
                ? ("REFUND".equals(direction) ? "REFUNDED" : "COMPLETED")
                : req.status().trim().toUpperCase(Locale.ROOT);
        if (!VALID_STATUSES.contains(status)) {
            throw new BadRequestException("Trạng thái giao dịch không hợp lệ");
        }

        PolicyConfig cfg = loadPolicy();
        long gross = req.grossAmountVnd() != null && req.grossAmountVnd() > 0
                ? req.grossAmountVnd()
                : cfg.devicePriceVnd();
        long depreciation = 0;
        long damageDeduction = 0;
        long accessoryDeduction = 0;
        long upgradeFund = 0;
        long net = gross;
        Integer monthsUsed = req.monthsUsed();
        String grade = normalizeGrade(req.conditionGrade());
        int missingAccessories = req.missingAccessories() != null ? Math.max(0, req.missingAccessories()) : 0;

        if ("REFUND".equals(direction)) {
            int m = monthsUsed != null && monthsUsed > 0 ? monthsUsed : cfg.trialMonths();
            monthsUsed = m;
            DepreciationPreviewResponse calc = calculateDepreciation(cfg, gross, m, grade, missingAccessories);
            depreciation = calc.depreciationVnd();
            damageDeduction = calc.damageDeductionVnd();
            accessoryDeduction = calc.accessoryDeductionVnd();
            upgradeFund = cfg.trialReturnFundShareVnd();
            net = calc.netRefundVnd();
        } else if ("INFLOW".equals(direction)
                && ("DEVICE_PACKAGE".equals(category) || "MONTHLY_SUBSCRIPTION".equals(category))) {
            upgradeFund = Math.round(cfg.monthlyFeeVnd() * (cfg.upgradeFundRatePercent() / 100.0));
        }

        String id = UUID.randomUUID().toString();
        String txCode = ("REFUND".equals(direction) ? "RET-" : "OUTFLOW".equals(direction) ? "CHI-" : "THU-")
                + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);

        jdbc.update("""
                INSERT INTO financial_transactions (
                    id, transaction_code, family_member_id, elder_id, elder_name,
                    category, direction, package_code, title,
                    gross_amount_vnd, depreciation_amount_vnd, damage_deduction_vnd,
                    accessory_deduction_vnd, upgrade_fund_vnd, net_amount_vnd,
                    months_used, condition_grade, missing_accessories,
                    status, payment_method, note
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                id,
                txCode,
                elder != null && elder.getFamilyMember() != null ? elder.getFamilyMember().getId() : null,
                elder != null ? elder.getId() : null,
                elder != null ? elder.getFullName() : null,
                category,
                direction,
                req.packageCode(),
                req.title().trim(),
                gross,
                depreciation,
                damageDeduction,
                accessoryDeduction,
                upgradeFund,
                net,
                monthsUsed,
                grade,
                missingAccessories,
                status,
                req.paymentMethod() != null && !req.paymentMethod().isBlank() ? req.paymentMethod().trim() : "QR_TRANSFER",
                req.note());

        return queryFinancialTransactions("WHERE id = ?", id).getFirst();
    }

    @Override
    @Transactional
    public FinancialTransactionView updateTransactionStatus(
            CustomUserDetails actor, String id, UpdateTransactionStatusRequest request) {
        if (actor == null || (actor.role() != UserRole.MANAGER && actor.role() != UserRole.ADMIN)) {
            throw new ForbiddenException();
        }
        ensureSchema();
        String status = request.status() == null ? "" : request.status().trim().toUpperCase(Locale.ROOT);
        if (!VALID_STATUSES.contains(status)) {
            throw new BadRequestException("Trạng thái giao dịch không hợp lệ: " + status);
        }

        List<FinancialTransactionView> existing = queryFinancialTransactions("WHERE id = ?", id);
        if (existing.isEmpty()) {
            throw new ResourceNotFoundException("Không tìm thấy giao dịch với ID: " + id);
        }
        jdbc.update("UPDATE financial_transactions SET status = ?, note = COALESCE(?, note) WHERE id = ?",
                status, request.note(), id);
        return queryFinancialTransactions("WHERE id = ?", id).getFirst();
    }

    private PolicyConfig loadPolicy() {
        return jdbc.queryForObject("""
                SELECT CAST(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.devicePriceVnd')) AS SIGNED) AS device_price_vnd,
                       CAST(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.monthlyFeeVnd')) AS SIGNED) AS monthly_fee_vnd,
                       CAST(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.trialMonths')) AS SIGNED) AS trial_months,
                       CAST(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.refundRatePercent')) AS SIGNED) AS refund_rate_percent,
                       CAST(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.upgradeFundRatePercent')) AS SIGNED) AS upgrade_fund_rate_percent,
                       CAST(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.trialReturnFundShareVnd')) AS SIGNED) AS trial_return_fund_share_vnd,
                       CAST(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.gradeADeductionPercent')) AS SIGNED) AS grade_a_deduction_percent,
                       CAST(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.gradeBDeductionPercent')) AS SIGNED) AS grade_b_deduction_percent,
                       CAST(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.gradeCDeductionPercent')) AS SIGNED) AS grade_c_deduction_percent,
                       CAST(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.missingAccessoryFeeVnd')) AS SIGNED) AS missing_accessory_fee_vnd,
                       CAST(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.lostDeviceDeductionPercent')) AS SIGNED) AS lost_device_deduction_percent,
                       updated_at
                FROM system_configs WHERE config_group = 'PACKAGE_POLICY' AND config_key = 'DEFAULT'
                """, (rs, rowNum) -> {
            Timestamp ts = rs.getTimestamp("updated_at");
            return new PolicyConfig(
                    rs.getLong("device_price_vnd"),
                    rs.getLong("monthly_fee_vnd"),
                    rs.getInt("trial_months"),
                    rs.getInt("refund_rate_percent"),
                    rs.getInt("upgrade_fund_rate_percent"),
                    rs.getLong("trial_return_fund_share_vnd"),
                    rs.getInt("grade_a_deduction_percent"),
                    rs.getInt("grade_b_deduction_percent"),
                    rs.getInt("grade_c_deduction_percent"),
                    rs.getLong("missing_accessory_fee_vnd"),
                    rs.getInt("lost_device_deduction_percent"),
                    ts == null ? null : ts.toLocalDateTime());
        });
    }

    private List<DepreciationRow> buildSchedule(PolicyConfig cfg) {
        double rate = Math.max(0.01, Math.min(1.0, cfg.refundRatePercent() / 100.0));
        int trialMonths = Math.max(1, cfg.trialMonths());
        long devicePrice = Math.max(0L, cfg.devicePriceVnd());
        List<DepreciationRow> rows = new ArrayList<>();
        for (int m : DEPRECIATION_MONTHS) {
            double factor = Math.pow(rate, m / (double) trialMonths);
            long remaining = Math.round(devicePrice * factor);
            long depreciation = Math.max(0L, devicePrice - remaining);
            rows.add(new DepreciationRow(
                    m,
                    Math.round(factor * 1000.0) / 10.0,
                    remaining,
                    depreciation,
                    m == trialMonths));
        }
        return rows;
    }

    private DepreciationPreviewResponse calculateDepreciation(
            PolicyConfig cfg, long devicePrice, int monthsUsed, String grade, int missingAccessories) {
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
                devicePrice,
                monthsUsed,
                trialMonths,
                cfg.refundRatePercent(),
                Math.round(factor * 1000.0) / 10.0,
                baseRemaining,
                depreciation,
                grade,
                damagePct,
                damageDeduction,
                missingAccessories,
                accessoryDeduction,
                netRefund);
    }

    private String normalizeGrade(String raw) {
        if (raw == null) return "A";
        String g = raw.trim().toUpperCase(Locale.ROOT);
        return switch (g) {
            case "B", "C", "LOST" -> g;
            default -> "A";
        };
    }

    private List<FinancialTransactionView> queryFinancialTransactions(String whereClause, Object... args) {
        String sql = """
                SELECT id, transaction_code, family_member_id, elder_id, elder_name,
                       category, direction, package_code, title,
                       gross_amount_vnd, depreciation_amount_vnd, damage_deduction_vnd,
                       accessory_deduction_vnd, upgrade_fund_vnd, net_amount_vnd,
                       months_used, condition_grade, missing_accessories,
                       status, payment_method, note, created_at,
                       caregiver_id, caregiver_name, service_request_id,
                       COALESCE(platform_fee_vnd, 0) AS platform_fee_vnd,
                       COALESCE(caregiver_net_vnd, 0) AS caregiver_net_vnd
                FROM financial_transactions
                """ + " " + whereClause + " ORDER BY created_at DESC";
        return jdbc.query(sql, (rs, rowNum) -> {
            Timestamp ts = rs.getTimestamp("created_at");
            Integer months = rs.getObject("months_used") != null ? rs.getInt("months_used") : null;
            String rawCategory = rs.getString("category");
            boolean isBooking = "BOOKING_PAYMENT".equals(rawCategory);
            String rawNote = rs.getString("note");
            String note = isBooking && rawNote != null && rawNote.startsWith("{")
                    ? "Đặt lịch chăm sóc Caregiver"
                    : rawNote;
            return new FinancialTransactionView(
                    rs.getString("id"),
                    rs.getString("transaction_code"),
                    isBooking ? "BOOKING" : "FINANCIAL",
                    rs.getString("family_member_id"),
                    rs.getString("elder_id"),
                    rs.getString("elder_name"),
                    isBooking ? "CARE_BOOKING" : rawCategory,
                    rs.getString("direction"),
                    rs.getString("package_code"),
                    rs.getString("title"),
                    rs.getLong("gross_amount_vnd"),
                    rs.getLong("depreciation_amount_vnd"),
                    rs.getLong("damage_deduction_vnd"),
                    rs.getLong("accessory_deduction_vnd"),
                    rs.getLong("upgrade_fund_vnd"),
                    rs.getLong("net_amount_vnd"),
                    months,
                    rs.getString("condition_grade"),
                    rs.getInt("missing_accessories"),
                    rs.getString("status"),
                    rs.getString("payment_method"),
                    note,
                    ts == null ? null : ts.toLocalDateTime(),
                    rs.getString("caregiver_id"),
                    rs.getString("caregiver_name"),
                    rs.getString("service_request_id"),
                    rs.getLong("platform_fee_vnd"),
                    rs.getLong("caregiver_net_vnd"));
        }, args);
    }
}
