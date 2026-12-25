package com.carenest.backend.service;

import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.security.CustomUserDetails;
import java.time.LocalDateTime;
import java.util.List;

public interface CaregiverWalletService {

    enum WithdrawMode {
        AVAILABLE_ONLY,
        FULL_LOCK
    }

    record CaregiverPolicyConfig(
            int commissionPercent,
            long minWalletVnd,
            int restrictedDailyJobLimit,
            LocalDateTime updatedAt) {
        public CaregiverPolicyConfig(int commissionPercent, long minWalletVnd, LocalDateTime updatedAt) {
            this(commissionPercent, minWalletVnd, 1, updatedAt);
        }
    }

    record CaregiverPolicyUpdateRequest(
            Integer commissionPercent,
            Long minWalletVnd,
            Integer restrictedDailyJobLimit) {
        public CaregiverPolicyUpdateRequest(Integer commissionPercent, Long minWalletVnd) {
            this(commissionPercent, minWalletVnd, null);
        }
    }

    record CommissionSplit(
            long grossVnd,
            int commissionPercent,
            long platformFeeVnd,
            long caregiverNetVnd) {}

    record WalletTransactionItem(
            String id,
            String transactionCode,
            String category,
            String direction,
            String title,
            long grossAmountVnd,
            long platformFeeVnd,
            long netAmountVnd,
            String status,
            String paymentMethod,
            String note,
            LocalDateTime createdAt) {}

    record CaregiverWalletResponse(
            String caregiverId,
            String caregiverName,
            long walletBalanceVnd,
            long minRequiredWalletVnd,
            long withdrawableAvailableVnd,
            boolean eligibleForJobs,
            int commissionPercent,
            int restrictedDailyJobLimit,
            int todayAssignedJobsCount,
            int completedJobsCount,
            long totalEarnedVnd,
            long totalWithdrawnVnd,
            List<WalletTransactionItem> transactions) {}

    record WalletTopUpRequest(Long amountVnd) {}

    record WalletWithdrawRequest(WithdrawMode mode, Long amountVnd) {}

    record CaregiverRevenueOrderItem(
            String transactionId,
            String transactionCode,
            String serviceRequestId,
            String category,
            String direction,
            String title,
            String elderName,
            long grossAmountVnd,
            long platformFeeVnd,
            long caregiverNetVnd,
            long netAmountVnd,
            String status,
            LocalDateTime createdAt) {}

    record CaregiverRevenueItem(
            String caregiverId,
            String fullName,
            String phone,
            long walletBalanceVnd,
            long minRequiredWalletVnd,
            boolean eligibleForJobs,
            int completedJobsCount,
            long totalGrossVnd,
            long totalPlatformFeeVnd,
            long totalCaregiverNetVnd,
            long totalTopUpVnd,
            long totalWithdrawnVnd,
            List<CaregiverRevenueOrderItem> transactions) {}

    CaregiverPolicyConfig getPolicy();

    CaregiverPolicyConfig updatePolicy(CustomUserDetails actor, CaregiverPolicyUpdateRequest request);

    CommissionSplit calculateSplit(long grossPriceVnd);

    CaregiverWalletResponse getWallet(CustomUserDetails actor);

    CaregiverWalletResponse topUp(CustomUserDetails actor, WalletTopUpRequest request);

    CaregiverWalletResponse withdraw(CustomUserDetails actor, WalletWithdrawRequest request);

    void recordBookingPayment(ServiceRequest request, LocalDateTime time);

    void recordBookingRefund(ServiceRequest request, LocalDateTime time, String reason);

    long settleCompletedJob(Caregiver caregiver, ServiceRequest request, LocalDateTime time);

    long settlePayLaterPayment(Caregiver caregiver, ServiceRequest request, LocalDateTime time);

    long sumHeldCaregiverWallets();

    List<CaregiverRevenueItem> listCaregiverRevenue(CustomUserDetails actor);
}
