package com.carenest.backend.service;

import com.carenest.backend.security.CustomUserDetails;
import java.time.LocalDateTime;
import java.util.List;

public interface PackagePolicyAndRevenueService {

    record PolicyConfig(
            long devicePriceVnd,
            long monthlyFeeVnd,
            int trialMonths,
            int refundRatePercent,
            int upgradeFundRatePercent,
            long trialReturnFundShareVnd,
            int gradeADeductionPercent,
            int gradeBDeductionPercent,
            int gradeCDeductionPercent,
            long missingAccessoryFeeVnd,
            int lostDeviceDeductionPercent,
            LocalDateTime updatedAt) {}

    record DepreciationRow(
            int month,
            double ratePercent,
            long remainingVnd,
            long depreciationVnd,
            boolean isTrialEnd) {}

    record PolicyResponse(
            PolicyConfig policy,
            List<DepreciationRow> depreciationSchedule) {}

    record DepreciationPreviewRequest(
            Long devicePriceVnd,
            Integer monthsUsed,
            String conditionGrade,
            Integer missingAccessories) {}

    record DepreciationPreviewResponse(
            long devicePriceVnd,
            int monthsUsed,
            int trialMonths,
            int refundRatePercent,
            double remainingRatePercent,
            long baseRemainingVnd,
            long depreciationVnd,
            String conditionGrade,
            int damageDeductionPercent,
            long damageDeductionVnd,
            int missingAccessories,
            long accessoryDeductionVnd,
            long netRefundVnd) {}

    record FinancialTransactionView(
            String id,
            String transactionCode,
            String source,
            String familyMemberId,
            String elderId,
            String elderName,
            String category,
            String direction,
            String packageCode,
            String title,
            long grossAmountVnd,
            long depreciationAmountVnd,
            long damageDeductionVnd,
            long accessoryDeductionVnd,
            long upgradeFundVnd,
            long netAmountVnd,
            Integer monthsUsed,
            String conditionGrade,
            int missingAccessories,
            String status,
            String paymentMethod,
            String note,
            LocalDateTime createdAt,
            String caregiverId,
            String caregiverName,
            String serviceRequestId,
            long platformFeeVnd,
            long caregiverNetVnd) {}

    record RevenueSummaryResponse(
            long totalGrossRevenueVnd,
            long totalRefundsVnd,
            long totalOperatingOutflowVnd,
            long totalOutflowVnd,
            long netRevenueVnd,
            long pendingInflowVnd,
            long pendingOutflowVnd,
            long totalUpgradeFundVnd,
            long totalDepreciationVnd,
            int totalCount,
            int completedCount,
            int pendingCount,
            int refundedCount,
            long caregiverEscrowWalletVnd,
            List<FinancialTransactionView> transactions) {}

    record CreateTransactionRequest(
            String elderId,
            String category,
            String direction,
            String packageCode,
            String title,
            Long grossAmountVnd,
            Integer monthsUsed,
            String conditionGrade,
            Integer missingAccessories,
            String status,
            String paymentMethod,
            String note) {}

    record UpdateTransactionStatusRequest(
            String status,
            String note) {}

    PolicyResponse getPolicy();

    PolicyResponse updatePolicy(CustomUserDetails actor, PolicyConfig config);

    DepreciationPreviewResponse previewDepreciation(DepreciationPreviewRequest request);

    void recordPackagePurchase(String familyMemberId, String elderId, String elderName, String packageName,
            String packageCode, Long amountPaidVnd, int camCount, boolean withWatch);

    void recordPackageCancellation(String familyMemberId, String elderId, String elderName,
            int monthsUsed, String conditionGrade, int missingAccessories);

    List<FinancialTransactionView> getMyTransactions(CustomUserDetails actor);

    RevenueSummaryResponse getManagerRevenue(CustomUserDetails actor);

    FinancialTransactionView createManagerTransaction(CustomUserDetails actor, CreateTransactionRequest request);

    FinancialTransactionView updateTransactionStatus(CustomUserDetails actor, String id,
            UpdateTransactionStatusRequest request);
}
