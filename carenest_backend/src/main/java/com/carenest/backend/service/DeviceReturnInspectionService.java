package com.carenest.backend.service;

import com.carenest.backend.security.CustomUserDetails;
import java.time.LocalDateTime;
import java.util.List;

public interface DeviceReturnInspectionService {

    record ReturnInspectionView(
            String id,
            String requestCode,
            String elderId,
            String elderName,
            String familyMemberId,
            String packageCode,
            String packageName,
            long devicePriceVnd,
            int expectedCameraCount,
            int expectedWatchCount,
            int expectedTotalDevices,
            int receivedCameraCount,
            int receivedWatchCount,
            int receivedTotalDevices,
            boolean quantityComplete,
            String returnedSerials,
            String returnReason,
            int monthsUsed,
            String conditionGrade,
            int missingAccessories,
            double remainingRatePercent,
            long baseRemainingVnd,
            long depreciationVnd,
            int damageDeductionPercent,
            long damageDeductionVnd,
            long accessoryDeductionVnd,
            long netRefundVnd,
            String status,
            String inspectionNote,
            String financialTransactionId,
            String inspectedBy,
            LocalDateTime inspectedAt,
            LocalDateTime refundedAt,
            LocalDateTime createdAt) {}

    record ActiveCycleView(
            String elderId,
            String elderName,
            String packageCode,
            String packageName,
            int cycleMonths,
            int deviceCount,
            String deviceSerials,
            LocalDateTime registeredAt,
            LocalDateTime cycleEndAt,
            long daysRemaining,
            boolean expired) {}

    record ReturnInspectionSummaryResponse(
            int pendingInspectionCount,
            int inspectedReadyCount,
            int refundedCount,
            long totalRefundedVnd,
            long totalDeductedVnd,
            List<ReturnInspectionView> items,
            List<ActiveCycleView> activeCycles) {}

    record CreateReturnRequest(
            String elderId,
            String returnReason,
            Integer monthsUsed,
            String inspectionNote) {}

    record InspectReturnRequest(
            Integer receivedCameraCount,
            Integer receivedWatchCount,
            String returnReason,
            Integer monthsUsed,
            String conditionGrade,
            Integer missingAccessories,
            String inspectionNote,
            Boolean refundNow) {}

    record UserNotificationView(
            String id,
            String category,
            String title,
            String body,
            String referenceCode,
            long amountVnd,
            boolean isRead,
            LocalDateTime createdAt) {}

    record PackageCancelRequestView(
            String id,
            String requestCode,
            String elderId,
            String elderName,
            String familyMemberId,
            String contactPhone,
            String packageCode,
            String packageName,
            String deviceSerials,
            String customerReason,
            String status,
            String staffNote,
            String handledBy,
            LocalDateTime handledAt,
            LocalDateTime createdAt) {}

    record CreatePackageCancelRequest(
            String elderId,
            String packageCode,
            String customerReason) {}

    record ResolvePackageCancelRequest(
            String outcome,
            String staffNote) {}

    ReturnInspectionSummaryResponse listInspections(CustomUserDetails actor);

    ReturnInspectionView createReturnRequest(CustomUserDetails actor, CreateReturnRequest request);

    ReturnInspectionView createReturnFromCancellation(
            String familyMemberId,
            String elderId,
            String elderName,
            List<String> cameraSerials,
            String watchSerial,
            String returnReason,
            Integer monthsUsed);

    ReturnInspectionView inspectReturn(CustomUserDetails actor, String id, InspectReturnRequest request);

    ReturnInspectionView completeRefund(CustomUserDetails actor, String id);

    List<UserNotificationView> listMyNotifications(CustomUserDetails actor);

    void markMyNotificationsRead(CustomUserDetails actor);

    PackageCancelRequestView requestPackageCancellation(CustomUserDetails actor, CreatePackageCancelRequest request);

    List<PackageCancelRequestView> listMyPackageCancelRequests(CustomUserDetails actor);

    List<PackageCancelRequestView> listAllPackageCancelRequests(CustomUserDetails actor);

    PackageCancelRequestView resolvePackageCancelRequest(
            CustomUserDetails actor, String id, ResolvePackageCancelRequest request);
}
