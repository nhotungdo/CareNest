package com.carenest.backend.service.impl;

import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.enums.*;
import com.carenest.backend.exception.*;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.ServiceRequestRepository;
import com.carenest.backend.repository.SystemConfigRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CareJobService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(isolation = Isolation.READ_COMMITTED)
public class CareJobServiceImpl implements CareJobService {
    private final ServiceRequestRepository requests;
    private final CaregiverRepository caregivers;
    private final ObjectMapper mapper;
    private final SystemConfigRepository configs;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.carenest.backend.service.CaregiverWalletService walletService;

    public void setWalletService(com.carenest.backend.service.CaregiverWalletService walletService) {
        this.walletService = walletService;
    }

    @Override
    @Transactional(readOnly = true)
    public Job read(CustomUserDetails actor, String id) {
        requireRole(actor);
        var request = requests.findByIdAndCaregiver_Id(id, actor.id())
                .orElseThrow(ResourceNotFoundException::new);
        requireEligible(request);
        return view(request, now());
    }

    @Override
    public Job checkIn(CustomUserDetails actor, String id, CheckIn input) {
        var request = lock(actor, id);
        var time = now();
        if (request.getCheckedInAt() != null) {
            return view(request, time);
        }
        if (request.getStatus() != ServiceRequestStatus.ASSIGNED) {
            throw new ConflictException("Chỉ ca đã được phân mới có thể check-in.");
        }
        if (requests.existsByCaregiver_IdAndStatus(actor.id(), ServiceRequestStatus.IN_PROGRESS)) {
            throw new ConflictException("Bạn đang thực hiện một ca chăm sóc khác.");
        }
        var start = request.getRequestedTime();
        Timing timing = Timing.ON_TIME;
        if (time.isBefore(start.minusMinutes(15))) {
            timing = Timing.EARLY;
        } else if (time.isAfter(start.plusMinutes(15))) {
            timing = Timing.LATE;
        }
        var lateReason = time.isAfter(start) ? required(input.reason(), "Nhập lý do check-in muộn.") : null;
        verifyCheckInLocation(request, input.location(), time);
        if (lateReason != null) {
            request.setLateCheckInReason(lateReason);
        }
        request.setCheckedInAt(time);
        request.setCheckInCategory(timing.name());
        request.setStatus(ServiceRequestStatus.IN_PROGRESS);
        return view(request, time);
    }

    private void verifyCheckInLocation(ServiceRequest request, CheckInLocation location, LocalDateTime time) {
        if (location == null || !inRange(location.latitude(), -90, 90)
                || !inRange(location.longitude(), -180, 180) || location.capturedAt() == null) {
            throw new ConflictException("Cần vị trí hiện tại hợp lệ để check-in.");
        }
        var receivedAt = time.atZone(CaregiverSchedule.WORK_ZONE).toInstant();
        if (location.capturedAt().isBefore(receivedAt.minusSeconds(30))
                || location.capturedAt().isAfter(receivedAt.plusSeconds(5))) {
            throw new ConflictException("Thời điểm lấy vị trí không hợp lệ. Hãy kiểm tra giờ thiết bị và thử lại.");
        }
        var payload = configs.findByConfigGroupAndConfigKey("CARE_CHECK_IN_POINT", request.getId())
                .filter(config -> Boolean.TRUE.equals(config.getIsActive()))
                .map(config -> config.getPayloadJson())
                .orElseThrow(this::missingCheckInPoint);
        try {
            var point = mapper.readTree(payload);
            double latitude = point.path("latitude").isNumber() ? point.path("latitude").asDouble() : Double.NaN;
            double longitude = point.path("longitude").isNumber() ? point.path("longitude").asDouble() : Double.NaN;
            if (request.getServiceAddress() == null || request.getServiceAddress().isBlank()
                    || !request.getServiceAddress().equals(point.path("serviceAddress").textValue())
                    || !inRange(latitude, -90, 90) || !inRange(longitude, -180, 180)) {
                throw missingCheckInPoint();
            }
            double meters = AutomaticAssignmentServiceImpl.distanceKm(
                    latitude, longitude, location.latitude(), location.longitude()) * 1000;
            if (meters > 100) {
                throw new ConflictException(
                        "Bạn đang ngoài bán kính 100 m của địa điểm chăm sóc (cách " + Math.round(meters) + " m).");
            }
        } catch (JsonProcessingException error) {
            throw missingCheckInPoint();
        }
    }

    private boolean inRange(Double value, double min, double max) {
        return value != null && value >= min && value <= max;
    }

    private ConflictException missingCheckInPoint() {
        return new ConflictException("Ca chưa có điểm check-in đã xác nhận cho địa chỉ thực hiện.");
    }

    @Override
    public Job progress(CustomUserDetails actor, String id, Progress input) {
        var request = lock(actor, id);
        requireInProgress(request);
        request.setCareProgress(input.notes().strip());
        return view(request, now());
    }

    @Override
    public Job checkout(CustomUserDetails actor, String id, Checkout input) {
        var request = lock(actor, id);
        var time = now();
        if (request.getCheckedOutAt() != null) {
            return view(request, time);
        }
        requireInProgress(request);
        required(request.getCareProgress(), "Cập nhật tiến độ trước khi check-out.");
        var end = request.getScheduledEnd();
        Timing timing = Timing.ON_TIME;
        if (time.isBefore(end.minusMinutes(15))) {
            timing = Timing.EARLY;
        } else if (time.isAfter(end.plusMinutes(15))) {
            timing = Timing.LATE;
        }

        var report = mapper.createObjectNode();
        report.put("physical", input.physical().name());
        report.put("mental", input.mental().name());
        report.put("summary", input.summary().strip());
        report.put("incident", input.incident());
        var reason = input.reason();
        if (time.isAfter(request.getRequestedTime())) {
            reason = required(reason, "Nhập lý do check-out sau giờ bắt đầu dịch vụ.");
        }
        if (reason != null && !reason.isBlank()) {
            report.put("checkoutReason", reason.strip());
            if (timing == Timing.EARLY) {
                request.setEarlyCheckOutReason(reason.strip());
            }
        }
        if (input.incident()) {
            report.put("incidentDescription", required(input.incidentDescription(), "Nhập mô tả sự cố."));
        }
        if (input.familyNotes() != null && !input.familyNotes().isBlank()) {
            report.put("familyNotes", input.familyNotes().strip());
        }
        request.setCareReport(report);
        request.setCheckedOutAt(time);
        request.setCheckOutCategory(timing.name());
        request.setStatus(ServiceRequestStatus.COMPLETED);
        if (walletService != null && request.getPaymentMethod() != BookingPaymentMethod.PAY_LATER) {
            walletService.settleCompletedJob(request.getCaregiver(), request, time);
        }
        return view(request, time);
    }

    @Override
    public Job confirmPayment(CustomUserDetails actor, String id) {
        var request = lock(actor, id);
        var time = now();
        if (request.getPaymentMethod() != BookingPaymentMethod.PAY_LATER) {
            throw new ConflictException("Ca này không thuộc hình thức thanh toán sau cho Caregiver.");
        }
        if (request.getStatus() != ServiceRequestStatus.COMPLETED || request.getCheckedOutAt() == null) {
            throw new ConflictException("Vui lòng hoàn thành và check-out ca chăm sóc trước khi xác nhận đã nhận tiền.");
        }
        if (walletService != null) {
            walletService.settlePayLaterPayment(request.getCaregiver(), request, time);
        } else {
            if (request.getPaidAt() == null) {
                request.setPaidAt(time);
            }
            if (request.getPayoutSettledAt() == null) {
                request.setPayoutSettledAt(time);
            }
        }
        return view(request, time);
    }

    private ServiceRequest lock(CustomUserDetails actor, String id) {
        requireRole(actor);
        var request = requests.findForAssignment(id).orElseThrow(ResourceNotFoundException::new);
        if (request.getCaregiver() == null || !actor.id().equals(request.getCaregiver().getId())) {
            throw new ResourceNotFoundException();
        }
        var caregiver = caregivers.findForUpdate(actor.id()).orElseThrow(ForbiddenException::new);
        if (caregiver.getAccountStatus() != AccountStatus.ACTIVE
                || caregiver.getRecruitmentStatus() != RecruitmentStatus.APPROVED) {
            throw new ForbiddenException();
        }
        requireEligible(request);
        return request;
    }

    private void requireEligible(ServiceRequest request) {
        var caregiver = request.getCaregiver();
        if (caregiver.getAccountStatus() != AccountStatus.ACTIVE
                || caregiver.getRecruitmentStatus() != RecruitmentStatus.APPROVED) {
            throw new ForbiddenException();
        }
        if ((request.getPaidAt() == null && request.getPaymentMethod() != BookingPaymentMethod.PAY_LATER)
                || request.getScheduledEnd() == null
                || !request.getScheduledEnd().isAfter(request.getRequestedTime())
                || request.getMatchingState() != ServiceRequest.MatchingState.CONFIRMED) {
            throw new ConflictException("Ca chưa đủ điều kiện chăm sóc.");
        }
    }

    private void requireRole(CustomUserDetails actor) {
        if (actor == null || actor.role() != UserRole.CAREGIVER) {
            throw new ForbiddenException();
        }
    }

    private void requireInProgress(ServiceRequest request) {
        if (request.getStatus() != ServiceRequestStatus.IN_PROGRESS || request.getCheckedInAt() == null) {
            throw new ConflictException("Ca chăm sóc chưa check-in hoặc đã kết thúc.");
        }
    }

    private String required(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new ConflictException(message);
        }
        return value.strip();
    }

    private Job view(ServiceRequest request, LocalDateTime time) {
        Long price = request.getBookedPriceVnd();
        Long fee = request.getPlatformFeeVnd();
        Long payout = request.getCaregiverPayoutVnd();
        if (price != null && price > 0 && (fee == null || payout == null) && walletService != null) {
            var split = walletService.calculateSplit(price);
            fee = split.platformFeeVnd();
            payout = split.caregiverNetVnd();
        }
        return new Job(request.getId(), request.getElder().getFullName(), request.getCaregiver().getFullName(),
                request.getStatus(), request.getRequestedTime(), request.getScheduledEnd(), time,
                request.getCheckedInAt(), request.getCheckInCategory(), request.getCareProgress(),
                request.getCheckedOutAt(), request.getCheckOutCategory(), request.getCareReport(),
                price, fee, payout, request.getPayoutSettledAt(),
                request.getPaymentMethod() != null ? request.getPaymentMethod() : BookingPaymentMethod.PAY_NOW,
                request.getPaidAt());
    }

    LocalDateTime now() {
        return LocalDateTime.now(CaregiverSchedule.WORK_ZONE).truncatedTo(ChronoUnit.MICROS);
    }
}
