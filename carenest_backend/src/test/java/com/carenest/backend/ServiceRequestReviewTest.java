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
