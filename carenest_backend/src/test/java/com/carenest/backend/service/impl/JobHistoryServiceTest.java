package com.carenest.backend.service.impl;

import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.CaregiverJobReview;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.enums.ServiceRequestStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.CaregiverJobReviewRepository;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.ServiceRequestRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.JobHistoryService.ReviewInput;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class JobHistoryServiceTest {
    private final ServiceRequestRepository requests = mock(ServiceRequestRepository.class);
    private final CaregiverJobReviewRepository ratings = mock(CaregiverJobReviewRepository.class);
    private final CaregiverRepository caregivers = mock(CaregiverRepository.class);
    private final JobHistoryServiceImpl service = new JobHistoryServiceImpl(requests, ratings, caregivers);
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
    void blocksCaregiverReviewsAndStaffHistory() {
        assertThatThrownBy(() -> service.reviews(actor("caregiver", UserRole.CAREGIVER), "caregiver", 0, 20))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.reviews(actor("caregiver", UserRole.CAREGIVER), "other", 0, 20))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.history(actor("staff", UserRole.STAFF), 0, 20))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(requests, ratings);
    }

    @Test
    void elderCanReadOwnJobHistory() {
        var request = booking();
        request.setId("elder-job");
        when(requests.findElderJobHistory(eq("elder"), any(), any(), eq(PageRequest.of(0, 20))))
                .thenReturn(new PageImpl<>(List.of(request)));
        when(ratings.findAllById(List.of("elder-job"))).thenReturn(List.of());

        var page = service.history(actor("elder", UserRole.ELDER), 0, 20);
        assertThat(page.items()).hasSize(1);
        assertThat(page.items().getFirst().id()).isEqualTo("elder-job");
    }

    @Test
    void caregiverHistoryOmitsReviews() {
        var request = booking();
        request.setId("job");
        when(requests.jobHistory(eq("caregiver"), eq(false), any(), any(), eq(PageRequest.of(0, 20))))
                .thenReturn(new PageImpl<>(List.of(request)));

        var review = service.history(actor("caregiver", UserRole.CAREGIVER), 0, 20).items().getFirst().review();

        assertThat(review).isNull();
        verifyNoInteractions(ratings);
    }

    @Test
    void familyCaregiverRatingListReturnsStarsWithoutReviewDetails() {
        var caregiver = new Caregiver();
        caregiver.setFullName("Caregiver");
        caregiver.setRecruitmentStatus(RecruitmentStatus.APPROVED);
        var rating = new CaregiverJobReview();
        rating.setStars((byte) 5);
        rating.setComment("Private feedback");
        rating.setReviewedAt(LocalDateTime.of(2026, 12, 17, 9, 0));
        var totals = mock(CaregiverJobReviewRepository.Totals.class);
        when(totals.getTotal()).thenReturn(1L);
        when(totals.getAverage()).thenReturn(5.0);
        when(caregivers.findById("caregiver")).thenReturn(Optional.of(caregiver));
        when(ratings.totals("caregiver")).thenReturn(totals);
        when(ratings.reviews("caregiver", PageRequest.of(0, 20))).thenReturn(new PageImpl<>(List.of(rating)));

        var review = service.reviews(actor, "caregiver", 0, 20)
                .reviews().items().getFirst();

        assertThat(review.stars()).isEqualTo(5);
        assertThat(review.comment()).isNull();
        assertThat(review.reviewedAt()).isNull();
        assertThat(review.reviewerName()).isNull();
    }

    @Test
    void managerReceivesCommentsFromTheirManagedBookings() {
        var request = booking();
        request.setId("job");
        request.getCaregiver().setFullName("Caregiver");
        request.getCaregiver().setPhone("0900000150");
        request.setCheckedInAt(request.getCheckedOutAt().minusMinutes(40));
        request.setCheckInCategory("LATE");
        request.setLateCheckInReason("Traffic");
        request.setCheckOutCategory("ON_TIME");
        var rating = new CaregiverJobReview();
        rating.setStars((byte) 2);
        rating.setComment("Private feedback");
        when(requests.findManagedReviewedBookings("manager", true, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(request)));
        when(ratings.extractReview(request)).thenReturn(Optional.of(rating));

        var review = service.managedReviews(actor("manager", UserRole.MANAGER), true, 0, 20).items().getFirst();

        assertThat(review.bookingId()).isEqualTo("job");
        assertThat(review.caregiverName()).isEqualTo("Caregiver");
        assertThat(review.caregiverPhone()).isEqualTo("0900000150");
        assertThat(review.stars()).isEqualTo(2);
        assertThat(review.comment()).isEqualTo("Private feedback");
        assertThat(review.checkedInAt()).isEqualTo(request.getCheckedInAt());
        assertThat(review.checkInCategory()).isEqualTo("LATE");
        assertThat(review.lateCheckInReason()).isEqualTo("Traffic");
        assertThat(review.checkedOutAt()).isEqualTo(request.getCheckedOutAt());
        assertThat(review.checkOutCategory()).isEqualTo("ON_TIME");
        assertThatThrownBy(() -> service.managedReviews(actor("caregiver", UserRole.CAREGIVER), true, 0, 20))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.managedReviews(actor, true, 0, 20)).isInstanceOf(ForbiddenException.class);
        verify(requests).findManagedReviewedBookings("manager", true, PageRequest.of(0, 20));
        verifyNoMoreInteractions(requests);
    }

    @Test
    void managerHandlesScopedLowRatingOnceAndPreservesTheReview() {
        var manager = actor("manager", UserRole.MANAGER);
        var request = booking();
        var rating = new CaregiverJobReview();
        rating.setStars((byte) 2);
        rating.setComment("Private feedback");
        var reviewedAt = request.getCheckedOutAt().plusMinutes(30);
        rating.setReviewedAt(reviewedAt);
        when(requests.findManagedReviewedBookingForUpdate("job", "manager")).thenReturn(Optional.of(request));
        when(ratings.extractReview(request)).thenReturn(Optional.of(rating));

        service.handleReview(manager, "job");
        var handledAt = rating.getHandledAt();
        service.handleReview(manager, "job");

        assertThat(handledAt).isNotNull();
        assertThat(rating.getHandledAt()).isEqualTo(handledAt);
        assertThat(rating.getStars()).isEqualTo((byte) 2);
        assertThat(rating.getComment()).isEqualTo("Private feedback");
        assertThat(rating.getReviewedAt()).isEqualTo(reviewedAt);
        verify(ratings, times(1)).save(rating);
        assertThatThrownBy(() -> service.handleReview(actor("other", UserRole.MANAGER), "job"))
                .isInstanceOf(ResourceNotFoundException.class);
        rating.setStars((byte) 4);
        assertThatThrownBy(() -> service.handleReview(manager, "job")).isInstanceOf(ConflictException.class);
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
