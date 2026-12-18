package com.carenest.backend;

import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.enums.ServiceRequestStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.ServiceRequestRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ServiceRequestService.Decision;
import com.carenest.backend.service.impl.ServiceRequestServiceImpl;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ServiceRequestReviewTest {
    private final ServiceRequestRepository repository = mock(ServiceRequestRepository.class);
    private final ServiceRequestServiceImpl service = new ServiceRequestServiceImpl(repository,
            mock(com.carenest.backend.repository.CatalogServiceRepository.class));
    private final CustomUserDetails family = actor("family", UserRole.FAMILY_MEMBER);

    @Test
    void rejectsAStaleDraftAndDoesNotApproveACancelledRequest() {
        var draft = draft();
        draft.setDraftVersion(1);
        when(repository.findFamilyDraftForUpdate("draft", "family")).thenReturn(Optional.of(draft));
        assertThatThrownBy(() -> service.decide(family, "draft", 0, Decision.APPROVE, null))
                .isInstanceOf(ConflictException.class);
        assertThat(draft.getStatus()).isEqualTo(ServiceRequestStatus.DRAFT_WAITING_FAMILY);

        when(repository.findFamilyDraftForUpdate("draft", "family")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.decide(family, "draft", 1, Decision.APPROVE, null))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(repository, never()).flush();
    }

    @Test
    void rejectsWithReasonAndOnlyTheElderCanAcknowledge() {
        var draft = draft();
        when(repository.findFamilyDraftForUpdate("draft", "family")).thenReturn(Optional.of(draft));
        assertThatThrownBy(() -> service.decide(family, "draft", 0, Decision.REJECT, " "))
                .isInstanceOf(BadRequestException.class);

        doAnswer(invocation -> {
            draft.setDraftVersion(1);
            return null;
        }).when(repository).flush();
        assertThat(service.decide(family, "draft", 0, Decision.REJECT, " Đổi kế hoạch ").rejectionReason())
                .isEqualTo("Đổi kế hoạch");
        assertThat(service.decide(family, "draft", 0, Decision.REJECT, "Đổi kế hoạch").status())
                .isEqualTo(ServiceRequestStatus.FAMILY_REJECTED);
        verify(repository, times(1)).flush();

        var rejected = ServiceRequestStatus.FAMILY_REJECTED;
        when(repository.findTop10ByElder_IdAndStatusAndFamilyRejectionReasonIsNotNullAndWatchRejectionSeenAtIsNullOrderByFamilyDecidedAtAsc("elder", rejected))
                .thenReturn(List.of(draft));
        assertThat(service.rejections(actor("elder", UserRole.ELDER))).singleElement()
                .satisfies(notice -> assertThat(notice.reason()).isEqualTo("Đổi kế hoạch"));

        when(repository.findForAssignment("draft")).thenReturn(Optional.of(draft));
        assertThatThrownBy(() -> service.acknowledgeRejection(actor("other", UserRole.ELDER), "draft"))
                .isInstanceOf(ResourceNotFoundException.class);
        service.acknowledgeRejection(actor("elder", UserRole.ELDER), "draft");
        assertThat(draft.getWatchRejectionSeenAt()).isNotNull();
    }

    @Test
    void approvingDoesNotPayOrAssignAndRequiresCurrentFamilyLink() {
        var draft = draft();
        when(repository.findFamilyDraftForUpdate("draft", "family")).thenReturn(Optional.of(draft));
        draft.getElder().setFamilyMember(null);
        assertThatThrownBy(() -> service.decide(family, "draft", 0, Decision.APPROVE, null))
                .isInstanceOf(ResourceNotFoundException.class);
        draft.getElder().setFamilyMember(draft.getFamilyMember());
        assertThat(service.decide(family, "draft", 0, Decision.APPROVE, null).status())
                .isEqualTo(ServiceRequestStatus.FAMILY_APPROVED);
        assertThat(draft.getPaidAt()).isNull();
        assertThat(draft.getCaregiver()).isNull();
    }

    @Test
    void shortNoticeDraftStaysPendingUntilFamilyApprovesWithAnEligibleTime() {
        var draft = draft();
        var now = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).withNano(0);
        var originalStart = now.plusHours(1);
        draft.setRequestedTime(originalStart);
        when(repository.findFamilyDraftForUpdate("draft", "family")).thenReturn(Optional.of(draft));

        assertThatThrownBy(() -> service.decide(family, "draft", 0, Decision.APPROVE, null))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("ít nhất 2 giờ");
        assertThat(draft.getStatus()).isEqualTo(ServiceRequestStatus.DRAFT_WAITING_FAMILY);
        assertThat(draft.getRequestedTime()).isEqualTo(originalStart);
        verify(repository, never()).flush();

        doAnswer(invocation -> {
            draft.setDraftVersion(1);
            return null;
        }).when(repository).flush();
        var newStart = now.plusHours(3);
        assertThat(service.decide(family, "draft", 0, Decision.APPROVE, null, newStart).requestedTime())
                .isEqualTo(newStart);
        assertThat(draft.getStatus()).isEqualTo(ServiceRequestStatus.FAMILY_APPROVED);
        assertThat(service.decide(family, "draft", 0, Decision.APPROVE, null, newStart).requestedTime())
                .isEqualTo(newStart);
        assertThatThrownBy(() -> service.decide(family, "draft", 0, Decision.APPROVE, null, newStart.plusHours(1)))
                .isInstanceOf(ConflictException.class);
        verify(repository, times(1)).flush();
    }

    @Test
    void draftCanBeRescheduledDuringItsOriginalWindowButNotAfterItEnds() {
        var now = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        var request = draft();
        request.getCatalogService().setDurationMinutes(120);
        request.setRequestedTime(now.minusHours(1));
        when(repository.findByIdAndFamilyMember_IdAndElder_FamilyMember_Id("draft", "family", "family"))
                .thenReturn(Optional.of(request));
        when(repository.findFamilyDraftForUpdate("draft", "family")).thenReturn(Optional.of(request));

        assertThat(service.detail(family, "draft").status())
                .isEqualTo(ServiceRequestStatus.DRAFT_WAITING_FAMILY);
        assertThatThrownBy(() -> service.decide(family, "draft", 0, Decision.APPROVE, null))
                .isInstanceOf(BadRequestException.class);

        request.setRequestedTime(now.minusHours(3));
        assertThatThrownBy(() -> service.detail(family, "draft"))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.decide(family, "draft", 0, Decision.APPROVE, null, now.plusHours(3)))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(repository, never()).flush();
    }

    @Test
    void overdueUnpaidBookingExpiresAndNotifiesElderWithAiVoiceMessage() {
        var companionSettings = mock(com.carenest.backend.repository.AiCompanionSettingRepository.class);
        var voiceProfiles = mock(com.carenest.backend.repository.AiVoiceProfileRepository.class);
        var speechClient = mock(com.carenest.backend.integration.googlecloud.GoogleCloudSpeechClient.class);
        var paymentAttempts = mock(com.carenest.backend.repository.BookingPaymentAttemptRepository.class);
        service.setWatchNotificationDependencies(companionSettings, voiceProfiles, speechClient, paymentAttempts);

        var overdue = draft();
        overdue.setServiceName("Hỗ trợ ăn uống");
        overdue.setStatus(ServiceRequestStatus.FAMILY_APPROVED);
        overdue.setRequestedTime(LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusMinutes(40));

        var pendingAttempt = new com.carenest.backend.entity.BookingPaymentAttempt();
        pendingAttempt.setId("pay-1");
        pendingAttempt.setStatus(com.carenest.backend.entity.BookingPaymentAttempt.Status.PENDING);

        when(repository.findExpiredDrafts(any(), any())).thenReturn(List.of());
        when(repository.findOverdueUnpaidApproved(any(), any())).thenReturn(List.of(overdue));
        when(paymentAttempts.findFirstByRequest_IdOrderByCreatedAtDescIdDesc("draft"))
                .thenReturn(Optional.of(pendingAttempt));

        service.deleteExpiredDrafts();

        assertThat(overdue.getStatus()).isEqualTo(ServiceRequestStatus.NOT_PERFORMED);
        assertThat(overdue.getMatchingState()).isEqualTo(ServiceRequest.MatchingState.MATCHING_FAILED);
        assertThat(overdue.getMatchingReason()).isEqualTo(ServiceRequestServiceImpl.PAYMENT_TIMEOUT_REASON);
        assertThat(overdue.getWatchRejectionSeenAt()).isNull();
        assertThat(pendingAttempt.getStatus()).isEqualTo(com.carenest.backend.entity.BookingPaymentAttempt.Status.EXPIRED);

        var setting = new com.carenest.backend.entity.AiCompanionSetting();
        setting.setElderHonorific("Mẹ");
        setting.setAiSelfPronoun("Con");
        when(companionSettings.findByElderId("elder")).thenReturn(Optional.of(setting));
        when(speechClient.textToSpeechBase64(anyString(), anyString(), anyDouble())).thenReturn("b64-audio");
        when(repository.findTop10ByElder_IdAndStatusAndFamilyRejectionReasonIsNotNullAndWatchRejectionSeenAtIsNullOrderByFamilyDecidedAtAsc(
                "elder", ServiceRequestStatus.FAMILY_REJECTED)).thenReturn(List.of());
        when(repository.findWatchStaffBusyNotices(eq("elder"), any())).thenReturn(List.of(overdue));

        var notices = service.rejections(actor("elder", UserRole.ELDER));
        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.noticeType()).isEqualTo("STAFF_BUSY_REBOOK");
            assertThat(notice.reason()).contains("Nhân viên bên CareNest đang bận", "mẹ hãy đặt lại vào ngày mai");
            assertThat(notice.voicePromptText()).contains("nhân viên bên CareNest đang bận", "mẹ hãy đặt lại vào ngày mai");
            assertThat(notice.audioBase64()).isEqualTo("b64-audio");
        });

        when(repository.findForAssignment("draft")).thenReturn(Optional.of(overdue));
        service.acknowledgeRejection(actor("elder", UserRole.ELDER), "draft");
        assertThat(overdue.getWatchRejectionSeenAt()).isNotNull();
    }

    @Test
    void paidAndAssignedBookingsProduceWatchVoiceNotices() {
        var companionSettings = mock(com.carenest.backend.repository.AiCompanionSettingRepository.class);
        var voiceProfiles = mock(com.carenest.backend.repository.AiVoiceProfileRepository.class);
        var speechClient = mock(com.carenest.backend.integration.googlecloud.GoogleCloudSpeechClient.class);
        var paymentAttempts = mock(com.carenest.backend.repository.BookingPaymentAttemptRepository.class);
        service.setWatchNotificationDependencies(companionSettings, voiceProfiles, speechClient, paymentAttempts);

        var paid = draft();
        paid.setId("paid-1");
        paid.setServiceName("Chuẩn bị bữa ăn");
        paid.setStatus(ServiceRequestStatus.FAMILY_APPROVED);
        paid.setPaidAt(LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")));

        var assigned = draft();
        assigned.setId("assigned-1");
        assigned.setServiceName("Chuẩn bị bữa ăn");
        assigned.setStatus(ServiceRequestStatus.ASSIGNED);
        var cg = new com.carenest.backend.entity.Caregiver();
        cg.setFullName("Nguyễn Văn A");
        assigned.setCaregiver(cg);

        when(speechClient.textToSpeechBase64(anyString(), anyString(), anyDouble())).thenReturn("b64-voice");
        when(repository.findWatchBookingProgressNotices(eq("elder"), any())).thenReturn(List.of(paid, assigned));

        var notices = service.rejections(actor("elder", UserRole.ELDER));
        assertThat(notices).hasSize(2);
        assertThat(notices.get(0).noticeType()).isEqualTo("BOOKING_PAID");
        assertThat(notices.get(1).noticeType()).isEqualTo("CAREGIVER_ASSIGNED");
        assertThat(notices.get(1).voicePromptText()).contains("Nguyễn Văn A");

        when(repository.findForAssignment("assigned-1")).thenReturn(Optional.of(assigned));
        service.acknowledgeRejection(actor("elder", UserRole.ELDER), "assigned-1");
        assertThat(assigned.getWatchRejectionSeenAt()).isNotNull();
    }

    private ServiceRequest draft() {
        var relation = new FamilyMember();
        relation.setId("family");
        var elder = new Elder();
        elder.setId("elder");
        elder.setFamilyMember(relation);
        var request = new ServiceRequest();
        request.setId("draft");
        request.setElder(elder);
        request.setFamilyMember(relation);
        var option = new com.carenest.backend.entity.CatalogService();
        option.setActive(true);
        option.setPriceVnd(150000);
        request.setCatalogService(option);
        request.setRequestedTime(LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(1));
        return request;
    }

    private static CustomUserDetails actor(String id, UserRole role) {
        return new CustomUserDetails(id, "000", role, true, false, null);
    }
}
