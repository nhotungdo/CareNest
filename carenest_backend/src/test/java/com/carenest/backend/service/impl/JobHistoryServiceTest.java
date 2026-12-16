package com.carenest.backend.service.impl;

import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.CaregiverJobReview;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.enums.ServiceRequestStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.repository.CaregiverJobReviewRepository;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.ServiceRequestRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.JobHistoryService.ReviewInput;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class JobHistoryServiceTest {
    private final ServiceRequestRepository requests = mock(ServiceRequestRepository.class);
    private final CaregiverJobReviewRepository ratings = mock(CaregiverJobReviewRepository.class);
    private final JobHistoryServiceImpl service =
            new JobHistoryServiceImpl(requests, ratings, mock(CaregiverRepository.class));
    private final CustomUserDetails actor = actor("family", UserRole.FAMILY_MEMBER);

    @Test
    void ratesOnlyOnceAfterCheckoutWithAReportAndRejectsFractionalStars() {
        var request = booking();
        when(requests.findFamilyDraftForUpdate("job", actor.id())).thenReturn(Optional.of(request));
        when(requests.findByIdAndFamilyMember_IdAndElder_FamilyMember_Id("job", actor.id(), actor.id()))
                .thenReturn(Optional.of(request));
        var input = new ReviewInput(BigDecimal.valueOf(5), "  Tốt  ");
        assertThatThrownBy(() -> service.rate(actor, "job", input)).isInstanceOf(ConflictException.class);
        request.setCareReport(new ObjectMapper().createObjectNode().put("summary", "Chăm sóc"));
        assertThatThrownBy(() -> service.rate(actor, "job", new ReviewInput(new BigDecimal("4.5"), null)))
                .isInstanceOf(BadRequestException.class);
        when(ratings.save(any(CaregiverJobReview.class))).thenAnswer(invocation -> invocation.getArgument(0));
        var review = service.rate(actor, "job", input);
        assertThat(review.stars()).isEqualTo(5);
        assertThat(review.comment()).isEqualTo("Tốt");
        assertThat(review.reviewerName()).isEqualTo("Khách hàng ẩn danh");
        when(ratings.existsById("job")).thenReturn(true);
        assertThatThrownBy(() -> service.rate(actor, "job", input)).isInstanceOf(ConflictException.class);
        verify(ratings, times(1)).save(any());
    }

    @Test
    void blocksCrossCaregiverReviewsAndWatchHistory() {
        assertThatThrownBy(() -> service.reviews(actor("caregiver", UserRole.CAREGIVER), "other", 0, 20))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.history(actor("elder", UserRole.ELDER), 0, 20))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(requests, ratings);
    }

    @Test
    void separatesExpiredBookingsFromStillActionableBookings() {
        var start = LocalDateTime.of(2026, 12, 15, 14, 0);
        var request = new ServiceRequest();
        request.setStatus(ServiceRequestStatus.FAMILY_APPROVED);
        request.setRequestedTime(start);
        request.setPaidAt(start.minusHours(1));
        assertThat(request.careStatusAt(start.minusSeconds(1))).isEqualTo("FAMILY_APPROVED");
        assertThat(request.careStatusAt(start)).isEqualTo("MATCHING_FAILED");
        request.setStatus(ServiceRequestStatus.ASSIGNED);
        request.setScheduledEnd(start.plusHours(1));
        assertThat(request.careStatusAt(start)).isEqualTo("ASSIGNED");
        assertThat(request.careStatusAt(start.plusHours(1))).isEqualTo("NOT_PERFORMED");
        request.setStatus(ServiceRequestStatus.IN_PROGRESS);
        assertThat(request.careStatusAt(start.plusHours(1))).isEqualTo("IN_PROGRESS");
    }

    private ServiceRequest booking() {
        var family = new FamilyMember();
        family.setId(actor.id());
        var elder = new Elder();
        elder.setFamilyMember(family);
        var request = new ServiceRequest();
        request.setElder(elder);
        request.setCaregiver(new Caregiver());
        request.setStatus(ServiceRequestStatus.COMPLETED);
        request.setCheckedOutAt(LocalDateTime.of(2025, 1, 1, 10, 0));
        return request;
    }

    private static CustomUserDetails actor(String id, UserRole role) {
        return new CustomUserDetails(id, null, role, true, false, null);
    }
}
