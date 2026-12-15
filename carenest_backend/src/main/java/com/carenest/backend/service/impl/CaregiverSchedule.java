package com.carenest.backend.service.impl;

import com.carenest.backend.entity.CaregiverAvailability;
import com.carenest.backend.enums.ServiceRequestStatus;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.repository.CaregiverAvailabilityRepository;
import com.carenest.backend.repository.ServiceRequestRepository;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CaregiverSchedule {
    static final ZoneId WORK_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final CaregiverAvailabilityRepository availability;
    private final ServiceRequestRepository requests;

    boolean available(String caregiverId, LocalDateTime start, LocalDateTime end) {
        return covers(slots(caregiverId, start, end), start, end)
                && !requests.hasAssignmentConflict(caregiverId, ServiceRequestStatus.IN_PROGRESS, start, end)
                && !requests.hasAssignmentConflict(caregiverId, ServiceRequestStatus.ASSIGNED, start, end);
    }

    // Both assignment and availability edits hold the same caregiver row lock.
    void requireCoverageAfterChange(CaregiverAvailability original, CaregiverAvailability replacement) {
        var assignments = requests.findByCaregiver_IdAndStatusAndScheduledEndGreaterThan(
                original.getCaregiverId(), ServiceRequestStatus.ASSIGNED, LocalDateTime.now(WORK_ZONE));
        var active = new ArrayList<>(assignments);
        active.addAll(requests.findByCaregiver_IdAndStatusAndScheduledEndGreaterThan(
                original.getCaregiverId(), ServiceRequestStatus.IN_PROGRESS, LocalDateTime.now(WORK_ZONE)));
        for (var assignment : active) {
            var start = assignment.getRequestedTime();
            var end = assignment.getScheduledEnd();
            if (!original.getStartsAt().isBefore(end) || !original.getEndsAt().isAfter(start)) {
                continue;
            }
            var proposed = new ArrayList<>(slots(original.getCaregiverId(), start, end));
            proposed.removeIf(slot -> original.getId().equals(slot.getId()));
            if (replacement != null) {
                proposed.add(replacement);
                proposed.sort(Comparator.comparing(CaregiverAvailability::getStartsAt));
            }
            if (!covers(proposed, start, end)) {
                throw new ConflictException("Khung giờ đang bao phủ một ca đã phân công.");
            }
        }
    }

    private List<CaregiverAvailability> slots(String id, LocalDateTime start, LocalDateTime end) {
        return availability.findByCaregiverIdAndStartsAtLessThanAndEndsAtGreaterThanOrderByStartsAt(id, end, start);
    }

    private boolean covers(List<CaregiverAvailability> slots, LocalDateTime start, LocalDateTime end) {
        LocalDateTime coveredUntil = start;
        for (var slot : slots) {
            if (slot.getStartsAt().isAfter(coveredUntil)) {
                return false;
            }
            if (slot.getEndsAt().isAfter(coveredUntil)) {
                coveredUntil = slot.getEndsAt();
            }
            if (!coveredUntil.isBefore(end)) {
                return true;
            }
        }
        return false;
    }
}
