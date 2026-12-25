package com.carenest.backend;

import com.carenest.backend.ai.CompanionResponseGuardrail;
import com.carenest.backend.ai.CompanionSafetyClassifier;
import com.carenest.backend.ai.FewShotDatasetLoader;
import com.carenest.backend.ai.VoiceCareRequestParser;
import com.carenest.backend.entity.*;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.enums.ServiceRequestStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.integration.gemini.GeminiClient;
import com.carenest.backend.integration.googlecloud.GoogleCloudSpeechClient;
import com.carenest.backend.repository.*;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.impl.CompanionServiceImpl;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.data.domain.PageImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CompanionServiceTest {
    private static final String FAMILY_ID = "d0000000-0000-0000-0000-000000000001";
    private static final String ELDER_ID = "e0000000-0000-0000-0000-000000000001";
    private static final String OTHER_ELDER_ID = "e0000000-0000-0000-0000-000000000099";
    private static final String WATCH_ID = "10000000-0000-0000-0000-000000000001";
    private static final String TEMPLATE_ID = "40000000-0000-0000-0000-000000000001";
    private static final String VOICE_ID = "50000000-0000-0000-0000-000000000001";
    private static final String SESSION_ID = "60000000-0000-0000-0000-000000000001";

    private AiCompanionSettingRepository settings;
    private AiPromptTemplateRepository templates;
    private AiVoiceProfileRepository voices;
    private AiCompanionSessionRepository sessions;
    private AiConversationTurnRepository turns;
    private ElderRepository elders;
    private SmartwatchRepository smartwatches;
    private VitalRecordRepository vitalRecords;
    private EmergencyAlertRepository alerts;
    private ServiceRequestRepository serviceRequests;
    private CatalogServiceRepository catalogServices;
    private GeminiClient geminiClient;
    private GoogleCloudSpeechClient speechClient;
    private CompanionServiceImpl service;

    @BeforeEach
    void setUp() {
        settings = mock(AiCompanionSettingRepository.class);
        templates = mock(AiPromptTemplateRepository.class);
        voices = mock(AiVoiceProfileRepository.class);
        sessions = mock(AiCompanionSessionRepository.class);
        turns = mock(AiConversationTurnRepository.class);
        elders = mock(ElderRepository.class);
        smartwatches = mock(SmartwatchRepository.class);
        vitalRecords = mock(VitalRecordRepository.class);
        alerts = mock(EmergencyAlertRepository.class);
        serviceRequests = mock(ServiceRequestRepository.class);
        catalogServices = mock(CatalogServiceRepository.class);
        geminiClient = mock(GeminiClient.class);
        speechClient = mock(GoogleCloudSpeechClient.class);

        var access = new UserDataAccess(elders);
        service = new CompanionServiceImpl(
                settings, templates, voices, sessions, turns,
                elders, smartwatches, vitalRecords, alerts, serviceRequests,
                catalogServices,
                access, geminiClient, speechClient,
                new CompanionSafetyClassifier(),
                new FewShotDatasetLoader(),
                new CompanionResponseGuardrail(),
                new VoiceCareRequestParser());

        when(elders.existsByIdAndGuardianId(ELDER_ID, FAMILY_ID)).thenReturn(true);
        when(speechClient.textToSpeechBase64(any(), any(), anyDouble())).thenReturn("");
    }

    @Test
    void watchVoiceReportsThatAutomaticRemindersWereRemoved() {
        when(sessions.findById(SESSION_ID)).thenReturn(Optional.of(activeSession()));
        when(settings.findByElderId(ELDER_ID)).thenReturn(Optional.of(defaultSetting()));
        when(voices.findById(VOICE_ID)).thenReturn(Optional.of(defaultVoice()));
        when(templates.findById(TEMPLATE_ID)).thenReturn(Optional.of(defaultTemplate()));

        var response = service.processVoiceTurn(familyActor(), SESSION_ID, new byte[0],
                "Lịch uống thuốc hôm nay của tôi như thế nào", false);

        assertThat(response.replyText()).isEqualTo("CareNest đã ngừng tính năng nhắc thuốc tự động ạ.");
        verifyNoInteractions(geminiClient);
    }

    @Test
    void discomfortPhraseAndForceSosBothTriggerEmergencyAlert() {
        var setting = defaultSetting();
        var session = activeSession();
        var elder = new Elder();
        elder.setId(ELDER_ID);
        var watch = watchFor(ELDER_ID);

        when(sessions.findById(SESSION_ID)).thenReturn(Optional.of(session));
        when(settings.findByElderId(ELDER_ID)).thenReturn(Optional.of(setting));
        when(voices.findById(VOICE_ID)).thenReturn(Optional.of(defaultVoice()));
        when(templates.findById(TEMPLATE_ID)).thenReturn(Optional.of(defaultTemplate()));
        when(elders.findById(ELDER_ID)).thenReturn(Optional.of(elder));
        when(smartwatches.findById(WATCH_ID)).thenReturn(Optional.of(watch));
        when(alerts.save(any())).thenAnswer(inv -> {
            EmergencyAlert alert = inv.getArgument(0);
            alert.setId("99000000-0000-0000-0000-000000000001");
            return alert;
        });

        var res = service.processVoiceTurn(familyActor(), SESSION_ID, new byte[0], "Tôi đau tức ngực, khó thở", false);

        assertThat(res.safetyEscalated()).isTrue();
        assertThat(res.emergencyAlertId()).isEqualTo("99000000-0000-0000-0000-000000000001");
        assertThat(session.getStatus()).isEqualTo("ESCALATED");
        verify(alerts).save(argThat(a ->
                a.getTriggerSource() == AlertTriggerSource.WATCH_SOS
                        && a.getAlertStatus() == AlertStatus.NEW));
        verifyNoInteractions(geminiClient);
    }

    @ParameterizedTest
    @CsvSource({
        "Mai lúc 8 giờ sáng nhờ người nhắc bà uống thuốc 30 phút, MEDICATION_REMINDER, Nhắc nhở uống thuốc",
        "Chiều mai lúc 3 giờ nhờ người qua trò chuyện với ông 1 tiếng, COMPANIONSHIP, Đồng hành và trò chuyện",
        "Sáng mai lúc 7 giờ rưỡi nhờ người đi dạo cùng bà 2 tiếng, TRAVEL_COMPANION, Đồng hành đi dạo và đi chơi"
    })
    void voiceBookingAsksPaymentChoiceThenCreatesFamilyDraft(String utterance, String code, String serviceName) {
        var elder = new Elder();
        elder.setId(ELDER_ID);
        var family = new FamilyMember();
        elder.setFamilyMember(family);
        var catalogService = new CatalogService();
        catalogService.setName(serviceName);
        catalogService.setPriceVnd(80000);
        List<AiConversationTurn> turnHistory = new ArrayList<>();

        when(sessions.findById(SESSION_ID)).thenReturn(Optional.of(activeSession()));
        when(settings.findByElderId(ELDER_ID)).thenReturn(Optional.of(defaultSetting()));
        when(voices.findById(VOICE_ID)).thenReturn(Optional.of(defaultVoice()));
        when(templates.findById(TEMPLATE_ID)).thenReturn(Optional.of(defaultTemplate()));
        when(elders.findById(ELDER_ID)).thenReturn(Optional.of(elder));
        when(catalogServices.resolveRequestService(any())).thenCallRealMethod();
        when(catalogServices.findByCodeAndActiveTrue(code)).thenReturn(Optional.of(catalogService));
        when(turns.findBySessionIdOrderByTurnIndexAsc(SESSION_ID)).thenAnswer(inv -> List.copyOf(turnHistory));
        when(turns.save(any())).thenAnswer(inv -> {
            AiConversationTurn t = inv.getArgument(0);
            turnHistory.add(t);
            return t;
        });

        var askPayment = service.processVoiceTurn(familyActor(), SESSION_ID, new byte[0], utterance, false);
        assertThat(askPayment.replyText()).contains("thanh toán ngay hay thanh toán sau");
        assertThat(askPayment.action()).isEqualTo("ask_payment_method");
        verify(serviceRequests, never()).save(any());

        var finalized = service.processVoiceTurn(familyActor(), SESSION_ID, new byte[0], "Thanh toán ngay", false);
        assertThat(finalized.replyText()).contains("thanh toán ngay trên điện thoại");
        verify(serviceRequests).save(argThat(draft ->
                draft.getStatus() == ServiceRequestStatus.DRAFT_WAITING_FAMILY
                        && draft.getPaymentMethod() == com.carenest.backend.enums.BookingPaymentMethod.PAY_NOW
                        && draft.getFamilyMember() == family
                        && draft.getCatalogService() == catalogService
                        && serviceName.equals(draft.getServiceName())));
        verifyNoInteractions(geminiClient);
    }

    @Test
    void normalVoiceTurnIncludesVitalSnapshotAndUpdatesConversationNote() {
        var setting = defaultSetting();
        var session = activeSession();
        var watch = watchFor(ELDER_ID);
        var vital = new VitalRecord();
        vital.setHeartRate(78);
        vital.setSpo2(98);

        when(sessions.findById(SESSION_ID)).thenReturn(Optional.of(session));
        when(settings.findByElderId(ELDER_ID)).thenReturn(Optional.of(setting));
        when(voices.findById(VOICE_ID)).thenReturn(Optional.of(defaultVoice()));
        when(templates.findById(TEMPLATE_ID)).thenReturn(Optional.of(defaultTemplate()));
        when(vitalRecords.findByElder_IdOrderByMeasuredAtDesc(eq(ELDER_ID), any()))
                .thenReturn(new PageImpl<>(List.of(vital)));
        when(smartwatches.findByElder_Id(ELDER_ID)).thenReturn(Optional.of(watch));
        when(geminiClient.generateReply(any(), eq("Hôm nay tôi thấy khỏe"), eq("gemini-3.5-flash-lite")))
                .thenReturn("Dạ con mừng quá ạ!");

        var res = service.processVoiceTurn(familyActor(), SESSION_ID, new byte[0], "Hôm nay tôi thấy khỏe", false);

        assertThat(res.safetyEscalated()).isFalse();
        assertThat(res.replyText()).isEqualTo("Dạ con mừng quá ạ!");
        assertThat(watch.getLastConversationNote()).contains("Hôm nay tôi thấy khỏe").contains("Dạ con mừng quá ạ!");
        verify(geminiClient).generateReply(argThat(prompt -> prompt.contains("Nhịp tim 78 bpm, SpO2 98%")),
                eq("Hôm nay tôi thấy khỏe"), eq("gemini-3.5-flash-lite"));
    }

    @Test
    void fallbackReplyUsesRealChildNameFromFamilyMember() {
        var setting = defaultSetting();
        var session = activeSession();
        var familyMember = new FamilyMember();
        familyMember.setFullName("Nguyễn Văn Minh");
        var elder = new Elder();
        elder.setId(ELDER_ID);
        elder.linkGuardian(familyMember, "Con trai", true);

        when(sessions.findById(SESSION_ID)).thenReturn(Optional.of(session));
        when(settings.findByElderId(ELDER_ID)).thenReturn(Optional.of(setting));
        when(voices.findById(VOICE_ID)).thenReturn(Optional.of(defaultVoice()));
        when(templates.findById(TEMPLATE_ID)).thenReturn(Optional.of(defaultTemplate()));
        when(elders.findById(ELDER_ID)).thenReturn(Optional.of(elder));
        when(geminiClient.generateReply(any(), any(), any())).thenReturn(GeminiClient.FALLBACK_UNAVAILABLE);

        var res = service.processVoiceTurn(familyActor(), SESSION_ID, new byte[0], "Nhớ con trai quá con ơi", false);

        assertThat(res.safetyEscalated()).isFalse();
        assertThat(res.replyText()).contains("Minh");
    }

    @Test
    void startSessionRejectsSmartwatchBelongingToAnotherElder() {
        var foreignWatch = watchFor(OTHER_ELDER_ID);
        when(smartwatches.findById(WATCH_ID)).thenReturn(Optional.of(foreignWatch));

        assertThatThrownBy(() -> service.startSession(familyActor(), ELDER_ID, WATCH_ID, "MANUAL_PTT"))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void bookingAsksForHoursAndWorkloadThenCreatesDraftAndAllowsHourRevision() {
        var setting = defaultSetting();
        var session = activeSession();
        var familyMember = new FamilyMember();
        familyMember.setId(FAMILY_ID);
        familyMember.setFullName("Nguyễn Văn Minh");
        var elder = new Elder();
        elder.setId(ELDER_ID);
        elder.linkGuardian(familyMember, "Con trai", true);

        var cleaning = new CatalogService();
        cleaning.setId("cat-clean");
        cleaning.setCode("HOUSE_CLEANING");
        cleaning.setName("Dọn dẹp không gian sinh hoạt");
        cleaning.setDurationMinutes(60);
        cleaning.setPriceVnd(100_000L);
        cleaning.setActive(true);

        List<AiConversationTurn> turnHistory = new ArrayList<>();
        List<ServiceRequest> savedDrafts = new ArrayList<>();

        when(sessions.findById(SESSION_ID)).thenReturn(Optional.of(session));
        when(settings.findByElderId(ELDER_ID)).thenReturn(Optional.of(setting));
        when(voices.findById(VOICE_ID)).thenReturn(Optional.of(defaultVoice()));
        when(templates.findById(TEMPLATE_ID)).thenReturn(Optional.of(defaultTemplate()));
        when(elders.findById(ELDER_ID)).thenReturn(Optional.of(elder));
        when(catalogServices.resolveRequestService("Dọn dẹp nhà cửa")).thenReturn(Optional.of(cleaning));
        when(turns.findBySessionIdOrderByTurnIndexAsc(SESSION_ID))
                .thenAnswer(inv -> List.copyOf(turnHistory));
        when(turns.save(any())).thenAnswer(inv -> {
            AiConversationTurn t = inv.getArgument(0);
            turnHistory.add(t);
            return t;
        });
        when(serviceRequests.findFirstByElder_IdAndStatusOrderByCreatedAtDesc(
                ELDER_ID, ServiceRequestStatus.DRAFT_WAITING_FAMILY))
                .thenAnswer(inv -> savedDrafts.isEmpty() ? Optional.empty() : Optional.of(savedDrafts.getLast()));
        when(serviceRequests.save(any())).thenAnswer(inv -> {
            ServiceRequest req = inv.getArgument(0);
            savedDrafts.add(req);
            return req;
        });

        // Turn 1: elder doesn't state hours or workload -> AI quotes 1-hour package price and asks how many hours
        var firstTurn = service.processVoiceTurn(
                familyActor(), SESSION_ID, new byte[0], "Thuê người dọn dẹp 9 giờ sáng mai", false);
        assertThat(firstTurn.replyText())
                .contains("1 tiếng giá 100.000 đồng")
                .contains("muốn đặt mấy tiếng");
        assertThat(savedDrafts).isEmpty();
        verify(serviceRequests, never()).save(any());

        // Turn 2: elder answers hours + workload -> AI quotes finalized schedule & price and asks pay now vs pay later
        var secondTurn = service.processVoiceTurn(
                familyActor(), SESSION_ID, new byte[0], "Làm 2 tiếng, dọn phòng khách và bếp", false);
        assertThat(secondTurn.replyText())
                .contains("đã chốt lịch")
                .contains("đặt 2 tiếng giá là 200.000 đồng")
                .doesNotContain("1 tiếng")
                .contains("muốn thanh toán ngay hay thanh toán sau");
        assertThat(secondTurn.action()).isEqualTo("ask_payment_method");
        assertThat(savedDrafts).isEmpty();

        // Turn 2b: elder chooses "Thanh toán ngay" -> creates draft for phone payment
        var payNowTurn = service.processVoiceTurn(
                familyActor(), SESSION_ID, new byte[0], "Thanh toán ngay", false);
        assertThat(payNowTurn.replyText())
                .contains("đã lên lịch")
                .contains("đặt 2 tiếng giá là 200.000 đồng")
                .contains("thanh toán ngay trên điện thoại")
                .contains("Đã lên lịch thành công, bố hãy chờ bên con báo lại khi có người nhận lịch ạ.")
                .doesNotContain("nháp")
                .doesNotContain("chờ gia đình duyệt");
        assertThat(savedDrafts).hasSize(1);
        ServiceRequest draft = savedDrafts.getFirst();
        assertThat(draft.getBookedPriceVnd()).isEqualTo(200_000L);
        assertThat(draft.getScheduledEnd()).isEqualTo(draft.getRequestedTime().plusMinutes(120));
        assertThat(draft.getElderVoiceTranscript()).contains("phòng khách, bếp");
        assertThat(draft.getPaymentMethod()).isEqualTo(com.carenest.backend.enums.BookingPaymentMethod.PAY_NOW);

        // Turn 3: elder revises to 3 hours -> states only "đặt 3 tiếng giá là 300.000 đồng"
        var thirdTurn = service.processVoiceTurn(
                familyActor(), SESSION_ID, new byte[0], "Đổi thành 3 tiếng nhé", false);
        assertThat(thirdTurn.replyText())
                .contains("đặt 3 tiếng giá là 300.000 đồng")
                .doesNotContain("1 tiếng")
                .contains("Đã lên lịch thành công, bố hãy chờ bên con báo lại khi có người nhận lịch ạ.")
                .doesNotContain("nháp")
                .doesNotContain("chờ gia đình duyệt");
        assertThat(draft.getBookedPriceVnd()).isEqualTo(300_000L);
        assertThat(draft.getScheduledEnd()).isEqualTo(draft.getRequestedTime().plusMinutes(180));
    }

    @Test
    void bookingEstimatesDurationFromWorkloadWhenHoursAreOmitted() {
        var setting = defaultSetting();
        var session = activeSession();
        var familyMember = new FamilyMember();
        familyMember.setId(FAMILY_ID);
        var elder = new Elder();
        elder.setId(ELDER_ID);
        elder.linkGuardian(familyMember, "Con trai", true);

        var cleaning = new CatalogService();
        cleaning.setId("cat-clean");
        cleaning.setCode("HOUSE_CLEANING");
        cleaning.setName("Dọn dẹp không gian sinh hoạt");
        cleaning.setDurationMinutes(60);
        cleaning.setPriceVnd(100_000L);
        cleaning.setActive(true);

        List<ServiceRequest> savedDrafts = new ArrayList<>();
        when(sessions.findById(SESSION_ID)).thenReturn(Optional.of(session));
        when(settings.findByElderId(ELDER_ID)).thenReturn(Optional.of(setting));
        when(voices.findById(VOICE_ID)).thenReturn(Optional.of(defaultVoice()));
        when(templates.findById(TEMPLATE_ID)).thenReturn(Optional.of(defaultTemplate()));
        when(elders.findById(ELDER_ID)).thenReturn(Optional.of(elder));
        when(catalogServices.resolveRequestService("Dọn dẹp nhà cửa")).thenReturn(Optional.of(cleaning));
        when(serviceRequests.save(any())).thenAnswer(inv -> {
            ServiceRequest req = inv.getArgument(0);
            savedDrafts.add(req);
            return req;
        });

        LocalDateTime tomorrow9Am = LocalDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
                .toLocalDate().plusDays(1).atTime(9, 0);
        List<com.carenest.backend.entity.AiConversationTurn> turnHistory = new ArrayList<>();
        when(turns.findBySessionIdOrderByTurnIndexAsc(SESSION_ID)).thenAnswer(inv -> new ArrayList<>(turnHistory));
        when(turns.save(any())).thenAnswer(inv -> {
            com.carenest.backend.entity.AiConversationTurn t = inv.getArgument(0);
            turnHistory.add(t);
            return t;
        });

        // Turn 1: workload mentioned without explicit hours -> AI suggests 3 tiếng and asks before creating draft
        var askRes = service.processVoiceTurn(
                familyActor(), SESSION_ID, new byte[0], "Đặt dọn cả nhà lúc 9 giờ sáng mai", false);
        assertThat(askRes.replyText())
                .contains("3 tiếng")
                .contains("muốn đặt mấy tiếng")
                .doesNotContain("Đã lên lịch thành công");
        assertThat(savedDrafts).isEmpty();

        // Turn 2: elder confirms 3 hours -> AI quotes and asks payment choice
        var askPayment = service.processVoiceTurn(
                familyActor(), SESSION_ID, new byte[0], "Đặt 3 tiếng nhé", false);
        assertThat(askPayment.replyText())
                .contains("đã chốt lịch")
                .contains("3 tiếng")
                .contains("300.000")
                .contains("thanh toán ngay hay thanh toán sau");
        assertThat(savedDrafts).isEmpty();

        // Turn 3: elder chooses "Thanh toán sau" -> creates PAY_LATER request
        var res = service.processVoiceTurn(
                familyActor(), SESSION_ID, new byte[0], "Thanh toán sau", false);
        assertThat(res.replyText())
                .contains("đã lên lịch")
                .contains("3 tiếng")
                .contains("300.000")
                .contains("thanh toán sau trực tiếp cho người chăm sóc")
                .contains("Đã lên lịch thành công, bố hãy chờ bên con báo lại khi có người nhận lịch ạ.")
                .doesNotContain("nháp")
                .doesNotContain("chờ gia đình duyệt");
        assertThat(savedDrafts).hasSize(1);
        assertThat(savedDrafts.getFirst().getRequestedTime()).isEqualTo(tomorrow9Am);
        assertThat(savedDrafts.getFirst().getScheduledEnd()).isEqualTo(tomorrow9Am.plusMinutes(180));
        assertThat(savedDrafts.getFirst().getBookedPriceVnd()).isEqualTo(300_000L);
        assertThat(savedDrafts.getFirst().getPaymentMethod())
                .isEqualTo(com.carenest.backend.enums.BookingPaymentMethod.PAY_LATER);
    }

    @Test
    void bookingAsksForExactHourAndDurationWhenOnlyVaguePeriodGiven() {
        var setting = defaultSetting();
        var session = activeSession();
        var familyMember = new FamilyMember();
        familyMember.setId(FAMILY_ID);
        var elder = new Elder();
        elder.setId(ELDER_ID);
        elder.linkGuardian(familyMember, "Con trai", true);

        var bathing = new CatalogService();
        bathing.setId("cat-bath");
        bathing.setCode("BATHING");
        bathing.setName("Tắm rửa & vệ sinh cá nhân");
        bathing.setDurationMinutes(60);
        bathing.setPriceVnd(120_000L);
        bathing.setActive(true);

        List<ServiceRequest> savedDrafts = new ArrayList<>();
        List<com.carenest.backend.entity.AiConversationTurn> turnHistory = new ArrayList<>();
        when(sessions.findById(SESSION_ID)).thenReturn(Optional.of(session));
        when(settings.findByElderId(ELDER_ID)).thenReturn(Optional.of(setting));
        when(voices.findById(VOICE_ID)).thenReturn(Optional.of(defaultVoice()));
        when(templates.findById(TEMPLATE_ID)).thenReturn(Optional.of(defaultTemplate()));
        when(elders.findById(ELDER_ID)).thenReturn(Optional.of(elder));
        when(catalogServices.resolveRequestService("Tắm rửa & vệ sinh cá nhân")).thenReturn(Optional.of(bathing));
        when(turns.findBySessionIdOrderByTurnIndexAsc(SESSION_ID)).thenAnswer(inv -> new ArrayList<>(turnHistory));
        when(turns.save(any())).thenAnswer(inv -> {
            com.carenest.backend.entity.AiConversationTurn t = inv.getArgument(0);
            turnHistory.add(t);
            return t;
        });
        when(serviceRequests.save(any())).thenAnswer(inv -> {
            ServiceRequest req = inv.getArgument(0);
            savedDrafts.add(req);
            return req;
        });

        // Turn 1: "chiều mai" without exact hour or duration -> AI must ask, NOT auto-book 1 tiếng
        var firstTurn = service.processVoiceTurn(
                familyActor(), SESSION_ID, new byte[0], "Đặt người đến vệ sinh cá nhân chiều mai", false);
        assertThat(firstTurn.replyText())
                .contains("muốn đặt mấy tiếng")
                .contains("mấy giờ")
                .doesNotContain("Đã lên lịch thành công");
        assertThat(savedDrafts).isEmpty();

        // Turn 2: elder answers "3 giờ, làm 2 tiếng" -> inherits "chiều mai" => 15:00 tomorrow, 120 mins, asks payment mode
        var secondTurn = service.processVoiceTurn(
                familyActor(), SESSION_ID, new byte[0], "3 giờ, làm 2 tiếng", false);
        assertThat(secondTurn.replyText()).contains("thanh toán ngay hay thanh toán sau");
        assertThat(savedDrafts).isEmpty();

        // Turn 3: elder answers "Trả sau"
        var thirdTurn = service.processVoiceTurn(
                familyActor(), SESSION_ID, new byte[0], "Trả sau", false);
        LocalDateTime tomorrow3Pm = LocalDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
                .toLocalDate().plusDays(1).atTime(15, 0);
        assertThat(thirdTurn.replyText())
                .contains("Đã lên lịch thành công")
                .contains("thanh toán sau trực tiếp cho người chăm sóc");
        assertThat(savedDrafts).hasSize(1);
        assertThat(savedDrafts.getFirst().getRequestedTime()).isEqualTo(tomorrow3Pm);
        assertThat(savedDrafts.getFirst().getScheduledEnd()).isEqualTo(tomorrow3Pm.plusMinutes(120));
        assertThat(savedDrafts.getFirst().getPaymentMethod())
                .isEqualTo(com.carenest.backend.enums.BookingPaymentMethod.PAY_LATER);
    }

    private static CustomUserDetails familyActor() {
        return new CustomUserDetails(FAMILY_ID, "0912345678", UserRole.FAMILY_MEMBER, true, false, null);
    }

    private static AiCompanionSetting defaultSetting() {
        var setting = new AiCompanionSetting();
        setting.setId("30000000-0000-0000-0000-000000000001");
        setting.setElderId(ELDER_ID);
        setting.setPromptTemplateId(TEMPLATE_ID);
        setting.setVoiceProfileId(VOICE_ID);
        return setting;
    }

    private static AiPromptTemplate defaultTemplate() {
        var template = new AiPromptTemplate();
        template.setId(TEMPLATE_ID);
        template.setCode("family_warm_default");
        template.setName("Default");
        template.setSystemPrompt("{{companion_name}} {{elder_honorific}} {{health_snapshot}}");
        template.setSafetyGuardrails("No diagnosis");
        template.setSampleGreeting("Hello");
        return template;
    }

    private static AiVoiceProfile defaultVoice() {
        var voice = new AiVoiceProfile();
        voice.setId(VOICE_ID);
        voice.setCode("vi_north");
        voice.setDisplayName("Mai Linh");
        voice.setProviderVoiceId("vi-VN-Neural2-A");
        return voice;
    }

    private static AiCompanionSession activeSession() {
        var session = new AiCompanionSession();
        session.setId(SESSION_ID);
        session.setElderId(ELDER_ID);
        session.setSmartwatchId(WATCH_ID);
        session.setAppliedTemplateId(TEMPLATE_ID);
        return session;
    }

    private static Smartwatch watchFor(String elderId) {
        var elder = new Elder();
        elder.setId(elderId);
        var watch = new Smartwatch();
        watch.setId(WATCH_ID);
        watch.setElder(elder);
        return watch;
    }
}
