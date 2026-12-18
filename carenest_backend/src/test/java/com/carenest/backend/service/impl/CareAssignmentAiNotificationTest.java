package com.carenest.backend.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.carenest.backend.entity.AiCompanionSetting;
import com.carenest.backend.entity.AiVoiceProfile;
import com.carenest.backend.entity.AssignmentOffer;
import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.CatalogService;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Manager;
import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.Gender;
import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.enums.ServiceRequestStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.integration.gemini.GeminiClient;
import com.carenest.backend.integration.googlecloud.GoogleCloudSpeechClient;
import com.carenest.backend.repository.AiCompanionSettingRepository;
import com.carenest.backend.repository.AiVoiceProfileRepository;
import com.carenest.backend.repository.AssignmentOfferRepository;
import com.carenest.backend.repository.BookingPaymentAttemptRepository;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.CatalogServiceRepository;
import com.carenest.backend.repository.ServiceRequestRepository;
import com.carenest.backend.security.CustomUserDetails;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class CareAssignmentAiNotificationTest {

    @Test
    void caregiverAssignedWatchNoticeUsesGeminiAiCopyAndCachesPerAssignment() {
        ServiceRequestRepository requests = mock(ServiceRequestRepository.class);
        ServiceRequestServiceImpl service = new ServiceRequestServiceImpl(
                requests, mock(CatalogServiceRepository.class));
        AiCompanionSettingRepository companionRepo = mock(AiCompanionSettingRepository.class);
        AiVoiceProfileRepository voiceRepo = mock(AiVoiceProfileRepository.class);
        GoogleCloudSpeechClient speech = mock(GoogleCloudSpeechClient.class);
        GeminiClient gemini = mock(GeminiClient.class);

        service.setWatchNotificationDependencies(
                companionRepo, voiceRepo, speech, mock(BookingPaymentAttemptRepository.class));
        service.setGeminiClient(gemini);

        Elder elder = new Elder();
        elder.setId("elder-1");
        elder.setFullName("Bà Lan");
        elder.setGender(Gender.FEMALE);

        Caregiver caregiver = new Caregiver();
        caregiver.setId("cg-1");
        caregiver.setFullName("Chị Hoa");

        ServiceRequest assigned = new ServiceRequest();
        assigned.setId("req-1");
        assigned.setElder(elder);
        assigned.setCaregiver(caregiver);
        assigned.setStatus(ServiceRequestStatus.ASSIGNED);
        assigned.setServiceName("Chăm sóc tại nhà");
        assigned.setRequestedTime(LocalDateTime.of(2026, 12, 19, 14, 30));

        AiCompanionSetting setting = new AiCompanionSetting();
        setting.setElderId("elder-1");
        setting.setCompanionName("An Bình");
        setting.setAiSelfPronoun("Cháu");
        setting.setElderHonorific("Bà");
        setting.setVoiceProfileId("voice-1");
        setting.setSpeechRate(new BigDecimal("0.95"));

        AiVoiceProfile voice = new AiVoiceProfile();
        voice.setId("voice-1");
        voice.setProviderVoiceId("vi-VN-Wavenet-A");

        String aiText = "Dạ bà ơi, cháu là An Bình báo tin vui là cô Chị Hoa đã nhận lịch Chăm sóc tại nhà lúc 14:30 ngày 19/12 rồi ạ.";
        when(requests.findWatchStaffBusyNotices(eq("elder-1"), any())).thenReturn(List.of());
        when(requests.findWatchBookingProgressNotices(eq("elder-1"), any())).thenReturn(List.of(assigned));
        when(companionRepo.findByElderId("elder-1")).thenReturn(Optional.of(setting));
        when(voiceRepo.findById("voice-1")).thenReturn(Optional.of(voice));
        when(gemini.generateReply(anyString(), anyString(), isNull())).thenReturn("\"" + aiText + "\"");
        when(speech.textToSpeechBase64(eq(aiText), eq("vi-VN-Wavenet-A"), anyDouble())).thenReturn("audio-b64");

        CustomUserDetails elderActor = new CustomUserDetails("elder-1", "090", UserRole.ELDER, true, false, null);
        var first = service.rejections(elderActor);
        var second = service.rejections(elderActor);

        assertThat(first).hasSize(1);
        assertThat(first.getFirst().noticeType()).isEqualTo("CAREGIVER_ASSIGNED");
        assertThat(first.getFirst().voicePromptText()).isEqualTo(aiText);
        assertThat(first.getFirst().audioBase64()).isEqualTo("audio-b64");
        assertThat(second.getFirst().voicePromptText()).isEqualTo(aiText);
        verify(gemini, times(1)).generateReply(anyString(), anyString(), isNull());
    }

    @Test
    void caregiverAssignedWatchNoticeFallsBackCleanlyWhenGeminiFails() {
        ServiceRequestRepository requests = mock(ServiceRequestRepository.class);
        ServiceRequestServiceImpl service = new ServiceRequestServiceImpl(
                requests, mock(CatalogServiceRepository.class));
        GeminiClient gemini = mock(GeminiClient.class);
        service.setGeminiClient(gemini);

        Elder elder = new Elder();
        elder.setId("elder-2");
        elder.setFullName("Ông Minh");
        elder.setGender(Gender.MALE);

        Caregiver caregiver = new Caregiver();
        caregiver.setId("cg-2");
        caregiver.setFullName("Anh Tuấn");

        ServiceRequest assigned = new ServiceRequest();
        assigned.setId("req-2");
        assigned.setElder(elder);
        assigned.setCaregiver(caregiver);
        assigned.setStatus(ServiceRequestStatus.ASSIGNED);
        assigned.setServiceName("Đo huyết áp");
        assigned.setRequestedTime(LocalDateTime.of(2026, 12, 19, 9, 0));

        when(requests.findWatchStaffBusyNotices(eq("elder-2"), any())).thenReturn(List.of());
        when(requests.findWatchBookingProgressNotices(eq("elder-2"), any())).thenReturn(List.of(assigned));
        when(gemini.generateReply(anyString(), anyString(), isNull())).thenReturn(GeminiClient.FALLBACK_UNAVAILABLE);

        var notices = service.rejections(
                new CustomUserDetails("elder-2", "091", UserRole.ELDER, true, false, null));

        assertThat(notices).hasSize(1);
        assertThat(notices.getFirst().noticeType()).isEqualTo("CAREGIVER_ASSIGNED");
        assertThat(notices.getFirst().voicePromptText())
                .contains("Anh Tuấn")
                .contains("Đo huyết áp")
                .doesNotContain("AI đang tạm gián đoạn");
    }

    @Test
    void caregiverAcceptanceInsertsAiFamilyNotification() {
        ServiceRequestRepository requests = mock(ServiceRequestRepository.class);
        CaregiverRepository caregivers = mock(CaregiverRepository.class);
        AssignmentOfferRepository offers = mock(AssignmentOfferRepository.class);
        CaregiverSchedule schedule = mock(CaregiverSchedule.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        CareLocationStore careLocations = mock(CareLocationStore.class);
        GeminiClient gemini = mock(GeminiClient.class);

        AutomaticAssignmentServiceImpl service = new AutomaticAssignmentServiceImpl(
                requests, caregivers, offers, schedule, jdbc, careLocations);
        service.setGeminiClient(gemini);

        LocalDateTime now = LocalDateTime.now(CaregiverSchedule.WORK_ZONE).withNano(0);
        FamilyMember family = new FamilyMember();
        family.setId("family-1");
        Manager manager = new Manager();
        manager.setId("mgr-1");
        Elder elder = new Elder();
        elder.setId("elder-1");
        elder.setFullName("Bà Lan");
        elder.setManagedByManager(manager);

        Caregiver caregiver = new Caregiver();
        caregiver.setId("cg-1");
        caregiver.setFullName("Chị Hoa");
        caregiver.setAccountStatus(AccountStatus.ACTIVE);
        caregiver.setRecruitmentStatus(RecruitmentStatus.APPROVED);

        CatalogService catalog = new CatalogService();
        catalog.setId("cat-1");

        ServiceRequest booking = new ServiceRequest();
        booking.setId("booking-1");
        booking.setFamilyMember(family);
        booking.setElder(elder);
        booking.setManager(manager);
        booking.setCatalogService(catalog);
        booking.setServiceName("Chăm sóc tại nhà");
        booking.setBookedPriceVnd(180_000L);
        booking.setPaidAt(now.minusMinutes(10));
        booking.setRequestedTime(now.plusHours(4));
        booking.setScheduledEnd(now.plusHours(6));
        booking.setStatus(ServiceRequestStatus.FAMILY_APPROVED);

        AssignmentOffer offer = new AssignmentOffer();
        offer.setId("offer-1");
        offer.setRequest(booking);
        offer.setCaregiver(caregiver);
        offer.setState(AssignmentOffer.State.PENDING);
        offer.setExpiresAt(now.plusMinutes(5));

        String aiBody = "Trợ lý AI báo: Chị Hoa đã nhận lịch Chăm sóc tại nhà cho Bà Lan.";
        when(offers.ownedBookingId("offer-1", "cg-1")).thenReturn(Optional.of("booking-1"));
        when(requests.findForAssignment("booking-1")).thenReturn(Optional.of(booking));
        when(offers.findByIdAndCaregiver_Id("offer-1", "cg-1")).thenReturn(Optional.of(offer));
        when(offers.findAllByRequest_IdAndState("booking-1", AssignmentOffer.State.PENDING)).thenReturn(List.of());
        when(caregivers.findForUpdate("cg-1")).thenReturn(Optional.of(caregiver));
        when(schedule.available(eq("cg-1"), any(), any())).thenReturn(true);
        when(gemini.generateReply(anyString(), anyString(), isNull())).thenReturn(aiBody);

        service.respond(
                new CustomUserDetails("cg-1", "092", UserRole.CAREGIVER, true, false, null),
                "offer-1",
                true);

        verify(jdbc).update(
                org.mockito.ArgumentMatchers.contains("INSERT INTO user_notifications"),
                anyString(),
                eq("family-1"),
                eq("elder-1"),
                eq("AI xác nhận: Chị Hoa đã nhận lịch"),
                eq(aiBody),
                eq("booking-1"),
                any(Timestamp.class));
    }

    @Test
    void acknowledgingPaidNoticeDoesNotHideAlreadyAssignedCaregiverNotice() {
        ServiceRequestRepository requests = mock(ServiceRequestRepository.class);
        ServiceRequestServiceImpl service = new ServiceRequestServiceImpl(
                requests, mock(CatalogServiceRepository.class));

        Elder elder = new Elder();
        elder.setId("elder-1");
        Caregiver caregiver = new Caregiver();
        caregiver.setId("cg-1");
        caregiver.setFullName("Chị Hoa");

        ServiceRequest assigned = new ServiceRequest();
        assigned.setId("req-1");
        assigned.setElder(elder);
        assigned.setCaregiver(caregiver);
        assigned.setStatus(ServiceRequestStatus.ASSIGNED);
        assigned.setPaidAt(LocalDateTime.now().minusMinutes(5));
        assigned.setAssignedAt(LocalDateTime.now());
        assigned.setWatchRejectionSeenAt(null);

        when(requests.findForAssignment("req-1")).thenReturn(Optional.of(assigned));

        CustomUserDetails elderActor = new CustomUserDetails("elder-1", "090", UserRole.ELDER, true, false, null);
        service.acknowledgeRejection(elderActor, "req-1", "BOOKING_PAID");
        assertThat(assigned.getWatchRejectionSeenAt()).isNull();

        service.acknowledgeRejection(elderActor, "req-1", "CAREGIVER_ASSIGNED");
        assertThat(assigned.getWatchRejectionSeenAt()).isNotNull();
    }
}
