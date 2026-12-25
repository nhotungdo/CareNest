package com.carenest.backend.service.impl;

import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.enums.ServiceRequestStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.ServiceRequestRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CaregiverWalletService;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CaregiverWalletServiceImpl implements CaregiverWalletService {
    public static final int DEFAULT_COMMISSION_PERCENT = 10;
    public static final long DEFAULT_MIN_WALLET_VND = 100_000L;
    public static final int DEFAULT_RESTRICTED_DAILY_JOB_LIMIT = 1;
    private static final String POLICY_GROUP = "CAREGIVER_WALLET_POLICY";
    private static final String POLICY_KEY = "DEFAULT";
    private static final List<ServiceRequestStatus> DAILY_JOB_STATUSES = List.of(
            ServiceRequestStatus.ASSIGNED,
            ServiceRequestStatus.IN_PROGRESS,
            ServiceRequestStatus.COMPLETED);

    private final JdbcTemplate jdbc;
    private final CaregiverRepository caregivers;
    private final ServiceRequestRepository requests;

    private void ensureDefaultPolicyRow() {
        jdbc.update("""
                INSERT INTO system_configs (id, config_group, config_key, payload_json, is_active)
                VALUES (UUID(), ?, ?, JSON_OBJECT('commissionPercent', ?, 'minWalletVnd', ?, 'restrictedDailyJobLimit', ?), TRUE)
                ON DUPLICATE KEY UPDATE config_key = config_key
                """, POLICY_GROUP, POLICY_KEY, DEFAULT_COMMISSION_PERCENT, DEFAULT_MIN_WALLET_VND, DEFAULT_RESTRICTED_DAILY_JOB_LIMIT);
    }

    @Override
    @Transactional(readOnly = true)
    public CaregiverPolicyConfig getPolicy() {
        List<CaregiverPolicyConfig> rows = jdbc.query("""
                SELECT COALESCE(CAST(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.commissionPercent')) AS SIGNED), 10) AS commission_pct,
                       COALESCE(CAST(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.minWalletVnd')) AS SIGNED), 100000) AS min_wallet,
                       COALESCE(CAST(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.restrictedDailyJobLimit')) AS SIGNED), 1) AS daily_limit,
                       updated_at
                FROM system_configs
                WHERE config_group = ? AND config_key = ?
                """, (rs, rowNum) -> {
            Timestamp ts = rs.getTimestamp("updated_at");
            return new CaregiverPolicyConfig(
                    Math.max(0, Math.min(50, rs.getInt("commission_pct"))),
                    Math.max(0L, rs.getLong("min_wallet")),
                    Math.max(0, Math.min(20, rs.getInt("daily_limit"))),
                    ts == null ? null : ts.toLocalDateTime());
        }, POLICY_GROUP, POLICY_KEY);
        if (!rows.isEmpty()) {
            return rows.getFirst();
        }
        return new CaregiverPolicyConfig(DEFAULT_COMMISSION_PERCENT, DEFAULT_MIN_WALLET_VND, DEFAULT_RESTRICTED_DAILY_JOB_LIMIT, null);
    }

    @Override
    @Transactional
    public CaregiverPolicyConfig updatePolicy(CustomUserDetails actor, CaregiverPolicyUpdateRequest request) {
        if (actor == null || (actor.role() != UserRole.MANAGER && actor.role() != UserRole.ADMIN)) {
            throw new ForbiddenException();
        }
        ensureDefaultPolicyRow();
        CaregiverPolicyConfig current = getPolicy();
        int pct = request != null && request.commissionPercent() != null
                ? request.commissionPercent()
                : current.commissionPercent();
        long minWallet = request != null && request.minWalletVnd() != null
                ? request.minWalletVnd()
                : current.minWalletVnd();
        int dailyLimit = request != null && request.restrictedDailyJobLimit() != null
                ? request.restrictedDailyJobLimit()
                : current.restrictedDailyJobLimit();
        if (pct < 0 || pct > 50) {
            throw new BadRequestException("Tỷ lệ hoa hồng hệ thống phải nằm trong khoảng 0% - 50%.");
        }
        if (minWallet < 0) {
            throw new BadRequestException("Mức ký quỹ tối thiểu không được âm.");
        }
        if (dailyLimit < 0 || dailyLimit > 20) {
            throw new BadRequestException("Giới hạn đơn/ngày khi ví dưới mức tối thiểu phải từ 0 đến 20.");
        }
        jdbc.update("""
                UPDATE system_configs
                SET payload_json = JSON_OBJECT('commissionPercent', ?, 'minWalletVnd', ?, 'restrictedDailyJobLimit', ?),
                    updated_at = CURRENT_TIMESTAMP
                WHERE config_group = ? AND config_key = ?
                """, pct, minWallet, dailyLimit, POLICY_GROUP, POLICY_KEY);
        return getPolicy();
    }

    @Override
    @Transactional
    public CommissionSplit calculateSplit(long grossPriceVnd) {
        long safeGross = Math.max(0L, grossPriceVnd);
        CaregiverPolicyConfig policy = getPolicy();
        long fee = Math.round(safeGross * (policy.commissionPercent() / 100.0));
        long net = Math.max(0L, safeGross - fee);
        return new CommissionSplit(safeGross, policy.commissionPercent(), fee, net);
    }

    @Override
    @Transactional(readOnly = true)
    public CaregiverWalletResponse getWallet(CustomUserDetails actor) {
        Caregiver cg = requireApprovedCaregiver(actor, false);
        CaregiverPolicyConfig policy = getPolicy();
        return buildWalletResponse(cg, policy);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CaregiverWalletResponse topUp(CustomUserDetails actor, WalletTopUpRequest request) {
        Caregiver cg = requireApprovedCaregiver(actor, true);
        CaregiverPolicyConfig policy = getPolicy();
        long amount = request == null || request.amountVnd() == null ? 0L : request.amountVnd();
        if (amount <= 0) {
            throw new BadRequestException("Vui lòng nhập số tiền nạp lớn hơn 0đ.");
        }
        long current = safeWallet(cg);
        long updated = current + amount;
        cg.setWalletBalanceVnd(updated);
        caregivers.save(cg);

        String txCode = "NAP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        jdbc.update("""
                INSERT INTO financial_transactions (
                    id, transaction_code, caregiver_id, caregiver_name,
                    category, direction, title,
                    gross_amount_vnd, depreciation_amount_vnd, damage_deduction_vnd,
                    accessory_deduction_vnd, upgrade_fund_vnd, platform_fee_vnd, caregiver_net_vnd, net_amount_vnd,
                    condition_grade, missing_accessories, status, payment_method, note
                ) VALUES (?, ?, ?, ?, 'CAREGIVER_TOPUP', 'INFLOW', ?, ?, 0, 0, 0, 0, 0, ?, ?, 'A', 0, 'COMPLETED', 'DEMO_QR', ?)
                """,
                UUID.randomUUID().toString(),
                txCode,
                cg.getId(),
                cg.getFullName(),
                "Nạp ký quỹ ví Caregiver (Demo)",
                amount,
                amount,
                amount,
                "Nạp trực tiếp từ ứng dụng Caregiver · Số dư sau nạp: " + updated + "đ");

        return buildWalletResponse(cg, policy);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CaregiverWalletResponse withdraw(CustomUserDetails actor, WalletWithdrawRequest request) {
        Caregiver cg = requireApprovedCaregiver(actor, true);
        CaregiverPolicyConfig policy = getPolicy();
        long balance = safeWallet(cg);
        if (balance <= 0) {
            throw new ConflictException("Số dư ví hiện tại đang là 0đ, không thể rút thêm.");
        }
        WithdrawMode mode = request != null && request.mode() != null
                ? request.mode()
                : WithdrawMode.AVAILABLE_ONLY;

        if (mode == WithdrawMode.FULL_LOCK) {
            throw new ConflictException(String.format(
                    "Cần giữ tối thiểu %,dđ trong ví để duy trì nhận đơn và trừ hoa hồng đơn trực tiếp. Bạn chỉ có thể rút phần tiền dư vượt mức này.",
                    policy.minWalletVnd()).replace(',', '.'));
        }
        long available = Math.max(0L, balance - policy.minWalletVnd());
        if (available <= 0) {
            throw new ConflictException(String.format(
                    "Số dư khả dụng là 0đ (hệ thống giữ lại tối thiểu %,dđ trong ví để duy trì nhận đơn và trừ phí đơn trực tiếp).",
                    policy.minWalletVnd()).replace(',', '.'));
        }
        long withdrawAmount = request != null && request.amountVnd() != null ? request.amountVnd() : available;
        if (withdrawAmount <= 0 || withdrawAmount > available) {
            throw new BadRequestException(String.format(
                    "Số tiền rút phải từ 1đ đến %,dđ (cần giữ lại tối thiểu %,dđ).",
                    available, policy.minWalletVnd()).replace(',', '.'));
        }
        cg.setWalletBalanceVnd(balance - withdrawAmount);
        String title = "Rút thu nhập khả dụng Caregiver";
        String note = "Đã giữ lại tối thiểu " + policy.minWalletVnd() + "đ trong ví";
        caregivers.save(cg);

        String txCode = "RUT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        jdbc.update("""
                INSERT INTO financial_transactions (
                    id, transaction_code, caregiver_id, caregiver_name,
                    category, direction, title,
                    gross_amount_vnd, depreciation_amount_vnd, damage_deduction_vnd,
                    accessory_deduction_vnd, upgrade_fund_vnd, platform_fee_vnd, caregiver_net_vnd, net_amount_vnd,
                    condition_grade, missing_accessories, status, payment_method, note
                ) VALUES (?, ?, ?, ?, 'CAREGIVER_WITHDRAW', 'OUTFLOW', ?, ?, 0, 0, 0, 0, 0, ?, ?, 'A', 0, 'COMPLETED', 'DEMO_BANK', ?)
                """,
                UUID.randomUUID().toString(),
                txCode,
                cg.getId(),
                cg.getFullName(),
                title,
                withdrawAmount,
                withdrawAmount,
                withdrawAmount,
                note);

        return buildWalletResponse(cg, policy);
    }

    @Override
    @Transactional
    public void recordBookingPayment(ServiceRequest request, LocalDateTime time) {
        if (request == null || request.getBookedPriceVnd() == null || request.getBookedPriceVnd() <= 0) {
            return;
        }
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM financial_transactions WHERE service_request_id = ? AND category = 'CARE_BOOKING'",
                Integer.class, request.getId());
        if (count != null && count > 0) {
            return;
        }
        CommissionSplit split = calculateSplit(request.getBookedPriceVnd());
        request.setPlatformFeeVnd(split.platformFeeVnd());
        request.setCaregiverPayoutVnd(split.caregiverNetVnd());

        String txCode = "DV-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        String familyId = request.getFamilyMember() != null ? request.getFamilyMember().getId() : null;
        String elderId = request.getElder() != null ? request.getElder().getId() : null;
        String elderName = request.getElder() != null ? request.getElder().getFullName() : null;
        String title = "Đặt lịch: " + (request.getServiceName() != null ? request.getServiceName() : "Chăm sóc");
        String note = String.format("Chiết khấu %d%% (Hệ thống +%dđ · Caregiver +%dđ)",
                split.commissionPercent(), split.platformFeeVnd(), split.caregiverNetVnd());

        try {
            jdbc.update("""
                    INSERT INTO financial_transactions (
                        id, transaction_code, family_member_id, elder_id, elder_name,
                        service_request_id, category, direction, title,
                        gross_amount_vnd, depreciation_amount_vnd, damage_deduction_vnd,
                        accessory_deduction_vnd, upgrade_fund_vnd, platform_fee_vnd, caregiver_net_vnd, net_amount_vnd,
                        condition_grade, missing_accessories, status, payment_method, note, created_at
                    ) VALUES (?, ?, ?, ?, ?, ?, 'CARE_BOOKING', 'INFLOW', ?, ?, 0, 0, 0, 0, ?, ?, ?, 'A', 0, 'COMPLETED', 'QR_TRANSFER', ?, ?)
                    """,
                    UUID.randomUUID().toString(),
                    txCode,
                    familyId,
                    elderId,
                    elderName,
                    request.getId(),
                    title,
                    split.grossVnd(),
                    split.platformFeeVnd(),
                    split.caregiverNetVnd(),
                    split.grossVnd(),
                    note,
                    Timestamp.valueOf(time != null ? time : LocalDateTime.now()));
        } catch (DuplicateKeyException ignored) {
            // Đã có giao dịch CARE_BOOKING cho service_request_id này (idempotent khi request song song)
        }
    }

    @Override
    @Transactional
    public void recordBookingRefund(ServiceRequest request, LocalDateTime time, String reason) {
        if (request == null || request.getPaidAt() == null
                || request.getBookedPriceVnd() == null || request.getBookedPriceVnd() <= 0) {
            return;
        }
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM financial_transactions WHERE service_request_id = ? AND category = 'CARE_BOOKING_REFUND'",
                Integer.class, request.getId());
        if (count != null && count > 0) {
            return;
        }
        String txCode = "HDV-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        String familyId = request.getFamilyMember() != null ? request.getFamilyMember().getId() : null;
        String elderId = request.getElder() != null ? request.getElder().getId() : null;
        String elderName = request.getElder() != null ? request.getElder().getFullName() : null;
        long amount = request.getBookedPriceVnd();
        try {
            jdbc.update("""
                    INSERT INTO financial_transactions (
                        id, transaction_code, family_member_id, elder_id, elder_name,
                        service_request_id, category, direction, title,
                        gross_amount_vnd, depreciation_amount_vnd, damage_deduction_vnd,
                        accessory_deduction_vnd, upgrade_fund_vnd, platform_fee_vnd, caregiver_net_vnd, net_amount_vnd,
                        condition_grade, missing_accessories, status, payment_method, note, created_at
                    ) VALUES (?, ?, ?, ?, ?, ?, 'CARE_BOOKING_REFUND', 'REFUND', ?, ?, 0, 0, 0, 0, 0, 0, ?, 'A', 0, 'REFUNDED', 'BANK_REFUND', ?, ?)
                    """,
                    UUID.randomUUID().toString(),
                    txCode,
                    familyId,
                    elderId,
                    elderName,
                    request.getId(),
                    "Hoàn tiền đơn chưa ghép được Caregiver: " + request.getServiceName(),
                    amount,
                    amount,
                    reason != null && !reason.isBlank() ? reason : "Hoàn 100% cho Người nhà do chưa ghép được Caregiver",
                    Timestamp.valueOf(time != null ? time : LocalDateTime.now()));
        } catch (DuplicateKeyException ignored) {
            // Đã có giao dịch CARE_BOOKING_REFUND cho service_request_id này (idempotent khi request song song)
        }
    }

    @Override
    @Transactional
    public long settleCompletedJob(Caregiver caregiver, ServiceRequest request, LocalDateTime time) {
        if (caregiver == null || request == null || request.getPayoutSettledAt() != null) {
            return 0L;
        }
        long gross = request.getBookedPriceVnd() == null ? 0L : Math.max(0L, request.getBookedPriceVnd());
        if (gross <= 0) {
            request.setPayoutSettledAt(time);
            return 0L;
        }
        long fee;
        long payout;
        if (request.getCaregiverPayoutVnd() != null && request.getPlatformFeeVnd() != null) {
            fee = request.getPlatformFeeVnd();
            payout = request.getCaregiverPayoutVnd();
        } else {
            CommissionSplit split = calculateSplit(gross);
            fee = split.platformFeeVnd();
            payout = split.caregiverNetVnd();
            request.setPlatformFeeVnd(fee);
            request.setCaregiverPayoutVnd(payout);
        }

        // Khóa dòng Caregiver (PESSIMISTIC_WRITE) để tránh race condition với withdraw/topUp đồng thời
        Caregiver locked = caregivers.findForUpdate(caregiver.getId()).orElse(caregiver);
        boolean isDirect = request.isDirectPayment();
        long currentBalance = safeWallet(locked);
        if (isDirect) {
            locked.setWalletBalanceVnd(Math.max(0L, currentBalance - fee));
        } else {
            locked.setWalletBalanceVnd(currentBalance + payout);
        }
        caregivers.save(locked);
        caregiver.setWalletBalanceVnd(locked.getWalletBalanceVnd());
        request.setPayoutSettledAt(time);

        if (isDirect) {
            String txCode = "TT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
            String familyId = request.getFamilyMember() != null ? request.getFamilyMember().getId() : null;
            String elderId = request.getElder() != null ? request.getElder().getId() : null;
            String elderName = request.getElder() != null ? request.getElder().getFullName() : null;
            int pct = gross > 0 ? (int) Math.round((fee * 100.0) / gross) : DEFAULT_COMMISSION_PERCENT;
            jdbc.update("""
                    INSERT INTO financial_transactions (
                        id, transaction_code, family_member_id, elder_id, elder_name,
                        caregiver_id, caregiver_name, service_request_id,
                        category, direction, title,
                        gross_amount_vnd, depreciation_amount_vnd, damage_deduction_vnd,
                        accessory_deduction_vnd, upgrade_fund_vnd, platform_fee_vnd, caregiver_net_vnd, net_amount_vnd,
                        condition_grade, missing_accessories, status, payment_method, note, created_at
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'CARE_BOOKING_DIRECT', 'COMMISSION', ?, ?, 0, 0, 0, 0, ?, ?, ?, 'A', 0, 'COMPLETED', 'DIRECT_CAREGIVER', ?, ?)
                    """,
                    UUID.randomUUID().toString(),
                    txCode,
                    familyId,
                    elderId,
                    elderName,
                    caregiver.getId(),
                    caregiver.getFullName(),
                    request.getId(),
                    "Thu trực tiếp: " + request.getServiceName(),
                    gross,
                    fee,
                    payout,
                    fee,
                    String.format("Khách trả trực tiếp %dđ · Trừ ví %d%% (-%dđ)", gross, pct, fee),
                    Timestamp.valueOf(time != null ? time : LocalDateTime.now()));
            return payout;
        }

        int updatedRows = jdbc.update("""
                UPDATE financial_transactions
                SET caregiver_id = ?, caregiver_name = ?, platform_fee_vnd = ?, caregiver_net_vnd = ?
                WHERE service_request_id = ? AND category = 'CARE_BOOKING'
                """,
                caregiver.getId(), caregiver.getFullName(), fee, payout, request.getId());

        if (updatedRows == 0) {
            String txCode = "DV-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
            String familyId = request.getFamilyMember() != null ? request.getFamilyMember().getId() : null;
            String elderId = request.getElder() != null ? request.getElder().getId() : null;
            String elderName = request.getElder() != null ? request.getElder().getFullName() : null;
            jdbc.update("""
                    INSERT INTO financial_transactions (
                        id, transaction_code, family_member_id, elder_id, elder_name,
                        caregiver_id, caregiver_name, service_request_id,
                        category, direction, title,
                        gross_amount_vnd, depreciation_amount_vnd, damage_deduction_vnd,
                        accessory_deduction_vnd, upgrade_fund_vnd, platform_fee_vnd, caregiver_net_vnd, net_amount_vnd,
                        condition_grade, missing_accessories, status, payment_method, note, created_at
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'CARE_BOOKING', 'INFLOW', ?, ?, 0, 0, 0, 0, ?, ?, ?, 'A', 0, 'COMPLETED', 'QR_TRANSFER', ?, ?)
                    """,
                    UUID.randomUUID().toString(),
                    txCode,
                    familyId,
                    elderId,
                    elderName,
                    caregiver.getId(),
                    caregiver.getFullName(),
                    request.getId(),
                    "Hoàn thành ca: " + request.getServiceName(),
                    gross,
                    fee,
                    payout,
                    gross,
                    "Giải ngân vào ví Caregiver sau Check-out",
                    Timestamp.valueOf(time != null ? time : LocalDateTime.now()));
        }
        return payout;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public long settlePayLaterPayment(Caregiver caregiver, ServiceRequest request, LocalDateTime time) {
        if (caregiver == null || request == null || request.getPayoutSettledAt() != null) {
            return 0L;
        }
        LocalDateTime effectiveTime = time != null ? time : LocalDateTime.now();
        long gross = request.getBookedPriceVnd() == null ? 0L : Math.max(0L, request.getBookedPriceVnd());
        if (gross <= 0) {
            if (request.getPaidAt() == null) {
                request.setPaidAt(effectiveTime);
            }
            request.setPayoutSettledAt(effectiveTime);
            return 0L;
        }
        long fee;
        long payout;
        int pct;
        if (request.getCaregiverPayoutVnd() != null && request.getPlatformFeeVnd() != null) {
            fee = request.getPlatformFeeVnd();
            payout = request.getCaregiverPayoutVnd();
            pct = (int) Math.round((fee * 100.0) / gross);
        } else {
            CommissionSplit split = calculateSplit(gross);
            fee = split.platformFeeVnd();
            payout = split.caregiverNetVnd();
            pct = split.commissionPercent();
            request.setPlatformFeeVnd(fee);
            request.setCaregiverPayoutVnd(payout);
        }

        // Khóa dòng Caregiver (PESSIMISTIC_WRITE) trước khi kiểm tra và trừ hoa hồng
        Caregiver locked = caregivers.findForUpdate(caregiver.getId()).orElse(caregiver);
        long balance = safeWallet(locked);
        if (balance < fee) {
            throw new ConflictException(String.format(
                    "Số dư ví hiện tại (%,dđ) không đủ để trừ hoa hồng %,dđ. Vui lòng nạp thêm vào Ví Caregiver.",
                    balance, fee).replace(',', '.'));
        }
        locked.setWalletBalanceVnd(balance - fee);
        caregivers.save(locked);
        caregiver.setWalletBalanceVnd(locked.getWalletBalanceVnd());
        if (request.getPaidAt() == null) {
            request.setPaidAt(effectiveTime);
        }
        request.setPayoutSettledAt(effectiveTime);

        String txCode = "HH-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        String familyId = request.getFamilyMember() != null ? request.getFamilyMember().getId() : null;
        String elderId = request.getElder() != null ? request.getElder().getId() : null;
        String elderName = request.getElder() != null ? request.getElder().getFullName() : null;
        String serviceName = request.getServiceName() != null ? request.getServiceName() : "Chăm sóc";
        String note = String.format(
                "Khách thanh toán trực tiếp %,dđ · Trừ %d%% hoa hồng (-%,dđ) từ ví · Thực nhận %,dđ",
                gross, pct, fee, payout).replace(',', '.');
        try {
            jdbc.update("""
                    INSERT INTO financial_transactions (
                        id, transaction_code, family_member_id, elder_id, elder_name,
                        caregiver_id, caregiver_name, service_request_id,
                        category, direction, title,
                        gross_amount_vnd, depreciation_amount_vnd, damage_deduction_vnd,
                        accessory_deduction_vnd, upgrade_fund_vnd, platform_fee_vnd, caregiver_net_vnd, net_amount_vnd,
                        condition_grade, missing_accessories, status, payment_method, note, created_at
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'CARE_BOOKING', 'INFLOW', ?, ?, 0, 0, 0, 0, ?, ?, ?, 'A', 0, 'COMPLETED', 'PAY_LATER_CAREGIVER', ?, ?)
                    """,
                    UUID.randomUUID().toString(),
                    txCode,
                    familyId,
                    elderId,
                    elderName,
                    caregiver.getId(),
                    caregiver.getFullName(),
                    request.getId(),
                    "Trừ hoa hồng (Thanh toán sau): " + serviceName,
                    gross,
                    fee,
                    payout,
                    fee,
                    note,
                    Timestamp.valueOf(effectiveTime));
        } catch (DuplicateKeyException ignored) {
            // Đã ghi nhận giao dịch hoa hồng cho service_request_id này
        }
        return fee;
    }

    @Override
    @Transactional(readOnly = true)
    public long sumHeldCaregiverWallets() {
        Long sum = jdbc.queryForObject(
                "SELECT COALESCE(SUM(wallet_balance_vnd), 0) FROM caregivers",
                Long.class);
        return sum == null ? 0L : sum;
    }

    @Override
    @Transactional(readOnly = true)
    public List<CaregiverRevenueItem> listCaregiverRevenue(CustomUserDetails actor) {
        if (actor == null || (actor.role() != UserRole.MANAGER && actor.role() != UserRole.ADMIN)) {
            throw new ForbiddenException();
        }
        CaregiverPolicyConfig policy = getPolicy();
        List<Caregiver> allCaregivers = caregivers.findByRecruitmentStatus(
                RecruitmentStatus.APPROVED, org.springframework.data.domain.Pageable.unpaged()).getContent();

        Map<String, List<CaregiverRevenueOrderItem>> txByCaregiver = new LinkedHashMap<>();
        jdbc.query("""
                SELECT id, transaction_code, caregiver_id, service_request_id, elder_name,
                       category, direction, title, gross_amount_vnd,
                       COALESCE(platform_fee_vnd, 0) AS platform_fee_vnd,
                       COALESCE(caregiver_net_vnd, 0) AS caregiver_net_vnd,
                       net_amount_vnd, status, created_at
                FROM financial_transactions
                WHERE caregiver_id IS NOT NULL
                ORDER BY created_at DESC
                """, rs -> {
            String cgId = rs.getString("caregiver_id");
            Timestamp ts = rs.getTimestamp("created_at");
            txByCaregiver.computeIfAbsent(cgId, k -> new ArrayList<>())
                    .add(new CaregiverRevenueOrderItem(
                            rs.getString("id"),
                            rs.getString("transaction_code"),
                            rs.getString("service_request_id"),
                            rs.getString("category"),
                            rs.getString("direction"),
                            rs.getString("title"),
                            rs.getString("elder_name"),
                            rs.getLong("gross_amount_vnd"),
                            rs.getLong("platform_fee_vnd"),
                            rs.getLong("caregiver_net_vnd"),
                            rs.getLong("net_amount_vnd"),
                            rs.getString("status"),
                            ts == null ? null : ts.toLocalDateTime()));
        });

        List<CaregiverRevenueItem> items = new ArrayList<>();
        for (Caregiver cg : allCaregivers) {
            List<CaregiverRevenueOrderItem> list = txByCaregiver.getOrDefault(cg.getId(), List.of());
            int completedJobs = 0;
            long totalGross = 0;
            long totalFee = 0;
            long totalNet = 0;
            long totalTopUp = 0;
            long totalWithdrawn = 0;
            for (CaregiverRevenueOrderItem item : list) {
                if (!"COMPLETED".equals(item.status())) continue;
                switch (item.category()) {
                    case "CARE_BOOKING", "CARE_BOOKING_DIRECT" -> {
                        completedJobs++;
                        totalGross += item.grossAmountVnd();
                        totalFee += item.platformFeeVnd();
                        totalNet += item.caregiverNetVnd();
                    }
                    case "CAREGIVER_TOPUP" -> totalTopUp += item.netAmountVnd();
                    case "CAREGIVER_WITHDRAW" -> totalWithdrawn += item.netAmountVnd();
                    default -> {
                    }
                }
            }
            long wallet = safeWallet(cg);
            items.add(new CaregiverRevenueItem(
                    cg.getId(),
                    cg.getFullName(),
                    cg.getPhone(),
                    wallet,
                    policy.minWalletVnd(),
                    cg.getAccountStatus() == AccountStatus.ACTIVE && wallet >= policy.minWalletVnd(),
                    completedJobs,
                    totalGross,
                    totalFee,
                    totalNet,
                    totalTopUp,
                    totalWithdrawn,
                    list));
        }
        items.sort(Comparator.comparingLong(CaregiverRevenueItem::totalGrossVnd).reversed()
                .thenComparingLong(CaregiverRevenueItem::walletBalanceVnd).reversed()
                .thenComparing(CaregiverRevenueItem::fullName));
        return items;
    }

    private CaregiverWalletResponse buildWalletResponse(Caregiver cg, CaregiverPolicyConfig policy) {
        List<WalletTransactionItem> items = jdbc.query("""
                SELECT id, transaction_code, category,
                       CASE
                           WHEN category = 'CARE_BOOKING' AND payment_method = 'PAY_LATER_CAREGIVER' THEN 'OUTFLOW'
                           WHEN category = 'CARE_BOOKING_DIRECT' THEN 'OUTFLOW'
                           ELSE direction
                       END AS effective_direction,
                       CASE
                           WHEN category = 'CARE_BOOKING_DIRECT' THEN CONCAT('Trừ hoa hồng: ', REPLACE(title, 'Thu trực tiếp: ', ''))
                           ELSE title
                       END AS effective_title,
                       gross_amount_vnd, COALESCE(platform_fee_vnd, 0) AS platform_fee_vnd,
                       CASE
                           WHEN category = 'CARE_BOOKING' AND payment_method = 'PAY_LATER_CAREGIVER' THEN COALESCE(platform_fee_vnd, 0)
                           WHEN category = 'CARE_BOOKING' THEN COALESCE(caregiver_net_vnd, 0)
                           WHEN category = 'CARE_BOOKING_DIRECT' THEN COALESCE(platform_fee_vnd, 0)
                           ELSE net_amount_vnd
                       END AS effective_net_vnd,
                       status, payment_method, note, created_at
                FROM financial_transactions
                WHERE caregiver_id = ?
                ORDER BY created_at DESC
                LIMIT 50
                """, (rs, rowNum) -> {
            Timestamp ts = rs.getTimestamp("created_at");
            return new WalletTransactionItem(
                    rs.getString("id"),
                    rs.getString("transaction_code"),
                    rs.getString("category"),
                    rs.getString("effective_direction"),
                    rs.getString("effective_title"),
                    rs.getLong("gross_amount_vnd"),
                    rs.getLong("platform_fee_vnd"),
                    rs.getLong("effective_net_vnd"),
                    rs.getString("status"),
                    rs.getString("payment_method"),
                    rs.getString("note"),
                    ts == null ? null : ts.toLocalDateTime());
        }, cg.getId());

        int completedJobs = 0;
        long totalEarned = 0;
        long totalWithdrawn = 0;
        for (WalletTransactionItem tx : items) {
            if (!"COMPLETED".equals(tx.status())) continue;
            if ("CARE_BOOKING".equals(tx.category())) {
                completedJobs++;
                if ("PAY_LATER_CAREGIVER".equals(tx.paymentMethod())) {
                    totalEarned += Math.max(0L, tx.grossAmountVnd() - tx.platformFeeVnd());
                } else {
                    totalEarned += tx.netAmountVnd();
                }
            } else if ("CARE_BOOKING_DIRECT".equals(tx.category())) {
                completedJobs++;
                totalEarned += Math.max(0L, tx.grossAmountVnd() - tx.platformFeeVnd());
            } else if ("CAREGIVER_WITHDRAW".equals(tx.category())) {
                totalWithdrawn += tx.netAmountVnd();
            }
        }
        long balance = safeWallet(cg);
        long available = Math.max(0L, balance - policy.minWalletVnd());
        boolean eligible = cg.getAccountStatus() == AccountStatus.ACTIVE
                && cg.getRecruitmentStatus() == RecruitmentStatus.APPROVED
                && balance >= policy.minWalletVnd();
        var today = LocalDateTime.now(CaregiverSchedule.WORK_ZONE).toLocalDate();
        int todayCount = (int) requests.countCaregiverDailyJobs(
                cg.getId(), DAILY_JOB_STATUSES, today.atStartOfDay(), today.plusDays(1).atStartOfDay());

        return new CaregiverWalletResponse(
                cg.getId(),
                cg.getFullName(),
                balance,
                policy.minWalletVnd(),
                available,
                eligible,
                policy.commissionPercent(),
                policy.restrictedDailyJobLimit(),
                todayCount,
                completedJobs,
                totalEarned,
                totalWithdrawn,
                items);
    }

    private Caregiver requireApprovedCaregiver(CustomUserDetails actor, boolean lockForUpdate) {
        if (actor == null || actor.role() != UserRole.CAREGIVER) {
            throw new ForbiddenException();
        }
        Caregiver cg = (lockForUpdate
                ? caregivers.findForUpdate(actor.id())
                : caregivers.findById(actor.id()))
                .orElseThrow(ResourceNotFoundException::new);
        if (cg.getAccountStatus() != AccountStatus.ACTIVE
                || cg.getRecruitmentStatus() != RecruitmentStatus.APPROVED) {
            throw new ForbiddenException();
        }
        return cg;
    }

    private long safeWallet(Caregiver cg) {
        return cg.getWalletBalanceVnd() == null ? 0L : Math.max(0L, cg.getWalletBalanceVnd());
    }
}
