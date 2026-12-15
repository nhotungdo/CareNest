package com.carenest.backend.service.impl;

import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.enums.*;
import com.carenest.backend.exception.*;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.ServiceRequestRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CareJobService;
import com.fasterxml.jackson.databind.ObjectMapper;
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
        if (request.getStatus() != ServiceRequestStatus.ASSIGNED
                || time.isBefore(request.getRequestedTime().minusMinutes(15))
                || !time.isBefore(request.getScheduledEnd())) {
            throw new ConflictException("Ngoài khung giờ check-in của ca.");
        }
        if (requests.existsByCaregiver_IdAndStatus(actor.id(), ServiceRequestStatus.IN_PROGRESS)) {
            throw new ConflictException("Bạn đang thực hiện một ca chăm sóc khác.");
        }
        var timing = time.isAfter(request.getRequestedTime().plusMinutes(15)) ? Timing.LATE : Timing.ON_TIME;
        if (timing == Timing.LATE) {
            request.setLateCheckInReason(required(input.reason(), "Nhập lý do check-in muộn."));
        }
        request.setCheckedInAt(time);
        request.setCheckInCategory(timing.name());
        request.setStatus(ServiceRequestStatus.IN_PROGRESS);
        return view(request, time);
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
            request.setEarlyCheckOutReason(required(input.earlyReason(), "Nhập lý do check-out sớm."));
        } else if (time.isAfter(end.plusMinutes(15))) {
            timing = Timing.LATE;
        }

        var report = mapper.createObjectNode();
        report.put("physical", input.physical().name());
        report.put("mental", input.mental().name());
        report.put("summary", input.summary().strip());
        report.put("incident", input.incident());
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
        if (request.getPaidAt() == null || request.getScheduledEnd() == null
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
        return new Job(request.getId(), request.getElder().getFullName(), request.getCaregiver().getFullName(),
                request.getStatus(), request.getRequestedTime(), request.getScheduledEnd(), time,
                request.getCheckedInAt(), request.getCheckInCategory(), request.getCareProgress(),
                request.getCheckedOutAt(), request.getCheckOutCategory(), request.getCareReport());
    }

    LocalDateTime now() {
        return LocalDateTime.now(CaregiverSchedule.WORK_ZONE).truncatedTo(ChronoUnit.MICROS);
    }
}
