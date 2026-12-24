package com.carenest.backend;

import com.carenest.backend.config.SecurityConfig;
import com.carenest.backend.controller.VoiceSupportController;
import com.carenest.backend.dto.response.EmergencyAlertResponse;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.entity.VoiceSupportMessage;
import com.carenest.backend.entity.VoiceSupportSession;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.AlertSeverity;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.enums.ElderProfileStatus;
import com.carenest.backend.enums.Gender;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.enums.VoiceSupportStatus;
import com.carenest.backend.enums.WorkShift;
import com.carenest.backend.exception.GlobalExceptionHandler;
import com.carenest.backend.repository.AdminRepository;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.FamilyMemberRepository;
import com.carenest.backend.repository.ManagerRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.repository.VoiceSupportMessageRepository;
import com.carenest.backend.repository.VoiceSupportSessionRepository;
import com.carenest.backend.security.ApiAccessDeniedHandler;
import com.carenest.backend.security.ApiAuthenticationEntryPoint;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.CustomUserDetailsService;
import com.carenest.backend.security.JwtTokenProvider;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.AlertStreamService;
import com.carenest.backend.service.EmergencyAlertService;
import com.carenest.backend.service.MonitoringShiftService;
import com.carenest.backend.service.StaffAttendanceService;
import com.carenest.backend.service.impl.VoiceSupportServiceImpl;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = VoiceSupportController.class, properties = {
        "carenest.jwt.secret=dGVzdC1vbmx5LWtleS10ZXN0LW9ubHkta2V5LXRlc3Q=",
        "carenest.jwt.expiration-ms=900000"
})
@Import({
        SecurityConfig.class,
        GlobalExceptionHandler.class,
        JwtTokenProvider.class,
        ApiAuthenticationEntryPoint.class,
        ApiAccessDeniedHandler.class,
        CustomUserDetailsService.class,
        UserDataAccess.class,
        VoiceSupportServiceImpl.class
})
class VoiceSupportBackendTest {
    private static final String FAMILY_ID = "d0000000-0000-0000-0000-000000000001";
    private static final String ELDER_ID = "e0000000-0000-0000-0000-000000000001";
    private static final String STAFF1_ID = "b0000000-0000-0000-0000-000000000001";
    private static final String STAFF2_ID = "b0000000-0000-0000-0000-000000000002";
    private static final String SESSION_ID = "60000000-0000-0000-0000-000000000001";
    private static final String ALERT_ID = "70000000-0000-0000-0000-000000000001";

    @Autowired MockMvc mvc;
    @Autowired JwtTokenProvider tokens;

    @MockitoBean AdminRepository admins;
    @MockitoBean com.carenest.backend.repository.SystemConfigRepository systemConfigs;
    @MockitoBean com.carenest.backend.repository.AdminOperationRepository adminOperations;
    @MockitoBean StaffRepository staffs;
    @MockitoBean ManagerRepository managers;
    @MockitoBean FamilyMemberRepository families;
    @MockitoBean CaregiverRepository caregivers;
    @MockitoBean ElderRepository elders;
    @MockitoBean VoiceSupportSessionRepository sessions;
    @MockitoBean VoiceSupportMessageRepository messages;
    @MockitoBean MonitoringShiftService shiftService;
    @MockitoBean EmergencyAlertService emergencyAlertService;
    @MockitoBean AlertStreamService streamService;
    @MockitoBean StaffAttendanceService staffAttendanceService;

    private FamilyMember family;
    private Elder elder;
    private Staff staff1;
    private Staff staff2;

    @BeforeEach
    void setUp() {
        family = new FamilyMember();
        family.setId(FAMILY_ID);
        family.setFullName("Nguyen Gia Dinh");
        family.setPhone("0912345678");
        family.setPasswordHash("$2a$10$dummy");
        family.setAccountStatus(AccountStatus.ACTIVE);

        elder = new Elder();
        elder.setId(ELDER_ID);
        elder.setFamilyMember(family);
        elder.setFullName("Nguyen Van An");
        elder.setDateOfBirth(LocalDate.of(1945, 5, 10));
        elder.setGender(Gender.MALE);
        elder.setHomeAddress("123 Le Loi, Q1");
        elder.setProfileStatus(ElderProfileStatus.ACTIVE);

        staff1 = makeStaff(STAFF1_ID, "STF-01", "Tran Minh Truc", "0902000222");
        staff2 = makeStaff(STAFF2_ID, "STF-02", "Nguyen Thu Ha", "0902000223");

        when(families.findById(FAMILY_ID)).thenReturn(Optional.of(family));
        when(families.findByIdAndAccountStatus(FAMILY_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(family));
        when(staffs.findById(STAFF1_ID)).thenReturn(Optional.of(staff1));
        when(staffs.findById(STAFF2_ID)).thenReturn(Optional.of(staff2));
        when(staffs.findByIdAndAccountStatus(STAFF1_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(staff1));
        when(staffs.findByIdAndAccountStatus(STAFF2_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(staff2));
        when(elders.findById(ELDER_ID)).thenReturn(Optional.of(elder));
        when(elders.existsByIdAndGuardianId(ELDER_ID, FAMILY_ID)).thenReturn(true);
    }

    @Test
    void uc23_requestAcceptTwoWayMessagesAndEndSession() throws Exception {
        String familyAuth = bearer(FAMILY_ID, UserRole.FAMILY_MEMBER);
        String staff1Auth = bearer(STAFF1_ID, UserRole.STAFF);
        String staff2Auth = bearer(STAFF2_ID, UserRole.STAFF);

        List<VoiceSupportMessage> savedMessages = new ArrayList<>();
        when(shiftService.findResponsibleStaffForElder(ELDER_ID)).thenReturn(Optional.of(staff1));
        when(sessions.findFirstByElder_IdAndSessionStatusInOrderByRequestedAtDesc(eq(ELDER_ID), any()))
                .thenReturn(Optional.empty());
        when(sessions.save(any(VoiceSupportSession.class))).thenAnswer(inv -> {
            VoiceSupportSession s = inv.getArgument(0);
            if (s.getId() == null) s.setId(SESSION_ID);
            if (s.getRequestedAt() == null) s.setRequestedAt(LocalDateTime.now());
            return s;
        });
        when(messages.save(any(VoiceSupportMessage.class))).thenAnswer(inv -> {
            VoiceSupportMessage m = inv.getArgument(0);
            if (m.getId() == null) m.setId(UUID.randomUUID().toString());
            if (m.getCreatedAt() == null) m.setCreatedAt(LocalDateTime.now());
            savedMessages.add(m);
            return m;
        });
        when(messages.findBySession_IdOrderByCreatedAtAsc(SESSION_ID)).thenAnswer(inv -> List.copyOf(savedMessages));

        // 1. Elder/Watch requests voice support -> 201 Created + SSE broadcast
        mvc.perform(post("/api/v1/voice-support/request")
                        .header("Authorization", familyAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "elderId": "e0000000-0000-0000-0000-000000000001",
                                  "requestReason": "Bác hơi chóng mặt muốn nói chuyện với nhân viên trực"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(SESSION_ID))
                .andExpect(jsonPath("$.data.sessionStatus").value("REQUESTED"))
                .andExpect(jsonPath("$.data.assignedStaffId").value(STAFF1_ID))
                .andExpect(jsonPath("$.data.deduplicated").value(false));

        verify(streamService).broadcastCustomEvent(eq("voice.requested"), any());

        VoiceSupportSession openSession = new VoiceSupportSession();
        openSession.setId(SESSION_ID);
        openSession.setElder(elder);
        openSession.setAssignedStaff(staff1);
        openSession.setSessionStatus(VoiceSupportStatus.REQUESTED);
        openSession.setRequestReason("Bác hơi chóng mặt");
        openSession.setRequestedAt(LocalDateTime.now());

        when(sessions.findById(SESSION_ID)).thenReturn(Optional.of(openSession));

        // 2. Staff 1 accepts -> 200 OK (CONNECTED)
        mvc.perform(patch("/api/v1/voice-support/" + SESSION_ID + "/accept")
                        .header("Authorization", staff1Auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sessionStatus").value("CONNECTED"))
                .andExpect(jsonPath("$.data.handledByStaffId").value(STAFF1_ID));

        // 3. Staff 2 tries to accept same session -> 409 Conflict
        mvc.perform(patch("/api/v1/voice-support/" + SESSION_ID + "/accept")
                        .header("Authorization", staff2Auth))
                .andExpect(status().isConflict());

        // 4. Staff 1 sends voice transcript message -> 200 OK
        mvc.perform(post("/api/v1/voice-support/" + SESSION_ID + "/messages")
                        .header("Authorization", staff1Auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "messageText": "Cháu nghe rõ rồi ạ, bác ngồi yên nhé.",
                                  "audioDurationSec": 4
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.messages[?(@.senderRole == 'STAFF')]").exists());

        // 5. Watch polls active session -> 200 OK with messages
        when(sessions.findFirstByElder_IdAndSessionStatusInOrderByRequestedAtDesc(eq(ELDER_ID), any()))
                .thenReturn(Optional.of(openSession));
        mvc.perform(get("/api/v1/voice-support/watch/active")
                        .param("elderId", ELDER_ID)
                        .header("Authorization", familyAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(SESSION_ID))
                .andExpect(jsonPath("$.data.sessionStatus").value("CONNECTED"));

        // 6. Staff 1 ends session -> 200 OK (COMPLETED)
        mvc.perform(patch("/api/v1/voice-support/" + SESSION_ID + "/end")
                        .header("Authorization", staff1Auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "summaryNote": "Bác đã ổn định sau khi uống nước và nghỉ ngơi."
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sessionStatus").value("COMPLETED"));
    }

    @Test
    void uc23_staffCanEscalateVoiceSupportToEmergencyAlert() throws Exception {
        String staff1Auth = bearer(STAFF1_ID, UserRole.STAFF);

        VoiceSupportSession active = new VoiceSupportSession();
        active.setId(SESSION_ID);
        active.setElder(elder);
        active.setHandledByStaff(staff1);
        active.setSessionStatus(VoiceSupportStatus.CONNECTED);
        active.setRequestReason("Bác khó thở");
        active.setRequestedAt(LocalDateTime.now());

        when(sessions.findById(SESSION_ID)).thenReturn(Optional.of(active));
        when(sessions.save(any(VoiceSupportSession.class))).thenAnswer(inv -> inv.getArgument(0));
        when(messages.save(any(VoiceSupportMessage.class))).thenAnswer(inv -> inv.getArgument(0));
        when(messages.findBySession_IdOrderByCreatedAtAsc(SESSION_ID)).thenReturn(List.of());
        when(emergencyAlertService.triggerSos(any(), any())).thenReturn(new EmergencyAlertResponse(
                ALERT_ID, ELDER_ID, AlertTriggerSource.WATCH_SOS, AlertStatus.NEW,
                LocalDateTime.now(), AlertSeverity.CRITICAL, STAFF1_ID, staff1.getFullName(),
                null, null, 1, LocalDateTime.now(), false,
                "Chuyển khẩn cấp", elder.getFullName(), false, null));

        mvc.perform(post("/api/v1/voice-support/" + SESSION_ID + "/escalate")
                        .header("Authorization", staff1Auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "summaryNote": "Bác có dấu hiệu khó thở, chuyển ngay sang cảnh báo SOS 115"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.sessionStatus").value("ESCALATED"))
                .andExpect(jsonPath("$.data.escalatedAlertId").value(ALERT_ID));
    }

    @Test
    void uc23_familyCannotAcceptVoiceSupportSession() throws Exception {
        mvc.perform(patch("/api/v1/voice-support/" + SESSION_ID + "/accept")
                        .header("Authorization", bearer(FAMILY_ID, UserRole.FAMILY_MEMBER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void uc23_staffUploadsRealWavVoiceClipAndWatchDownloadsAudio() throws Exception {
        String staff1Auth = bearer(STAFF1_ID, UserRole.STAFF);
        String familyAuth = bearer(FAMILY_ID, UserRole.FAMILY_MEMBER);

        VoiceSupportSession active = new VoiceSupportSession();
        active.setId(SESSION_ID);
        active.setElder(elder);
        active.setHandledByStaff(staff1);
        active.setSessionStatus(VoiceSupportStatus.CONNECTED);
        active.setRequestReason("Bác cần hỗ trợ");
        active.setRequestedAt(LocalDateTime.now());

        List<VoiceSupportMessage> savedMsgs = new ArrayList<>();
        when(sessions.findById(SESSION_ID)).thenReturn(Optional.of(active));
        when(messages.save(any(VoiceSupportMessage.class))).thenAnswer(inv -> {
            VoiceSupportMessage m = inv.getArgument(0);
            if (m.getId() == null) m.setId(UUID.randomUUID().toString());
            if (m.getCreatedAt() == null) m.setCreatedAt(LocalDateTime.now());
            savedMsgs.add(m);
            return m;
        });
        when(messages.findBySession_IdOrderByCreatedAtAsc(SESSION_ID)).thenAnswer(inv -> List.copyOf(savedMsgs));

        byte[] wavHeader = new byte[]{'R', 'I', 'F', 'F', 36, 0, 0, 0, 'W', 'A', 'V', 'E'};
        MockMultipartFile wavFile = new MockMultipartFile("audio", "staff.wav", "audio/wav", wavHeader);

        // 1. Staff submits voice transcript -> 200 OK, text stored in MySQL only (hasAudio = false)
        mvc.perform(multipart("/api/v1/voice-support/" + SESSION_ID + "/voice")
                        .file(wavFile)
                        .param("messageText", "Bác ngồi yên cháu đang xem camera ạ")
                        .param("audioDurationSec", "3")
                        .header("Authorization", staff1Auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.messages[0].messageText").value("Bác ngồi yên cháu đang xem camera ạ"))
                .andExpect(jsonPath("$.data.messages[0].hasAudio").value(false));

        VoiceSupportMessage saved = savedMsgs.getFirst();
        when(messages.findById(saved.getId())).thenReturn(Optional.of(saved));

        // 2. Audio binary download returns 404 (text-only storage in MySQL)
        mvc.perform(get("/api/v1/voice-support/messages/" + saved.getId() + "/audio")
                        .header("Authorization", familyAuth))
                .andExpect(status().isNotFound());

        // 3. Invalid mime type rejected -> 400 Bad Request
        MockMultipartFile badFile = new MockMultipartFile("audio", "bad.txt", "text/plain", "hello".getBytes());
        mvc.perform(multipart("/api/v1/voice-support/" + SESSION_ID + "/voice")
                        .file(badFile)
                        .header("Authorization", staff1Auth))
                .andExpect(status().isBadRequest());
    }

    @Test
    void uc23_sessionsAreScopedToHandlingStaffOrActiveShift() throws Exception {
        String staff1Auth = bearer(STAFF1_ID, UserRole.STAFF);
        String staff2Auth = bearer(STAFF2_ID, UserRole.STAFF);

        VoiceSupportSession handledByStaff1 = new VoiceSupportSession();
        handledByStaff1.setId(SESSION_ID);
        handledByStaff1.setElder(elder);
        handledByStaff1.setHandledByStaff(staff1);
        handledByStaff1.setSessionStatus(VoiceSupportStatus.COMPLETED);
        handledByStaff1.setRequestedAt(LocalDateTime.now());

        String requestedId = "60000000-0000-0000-0000-000000000002";
        VoiceSupportSession unhandled = new VoiceSupportSession();
        unhandled.setId(requestedId);
        unhandled.setElder(elder);
        unhandled.setSessionStatus(VoiceSupportStatus.REQUESTED);
        unhandled.setRequestedAt(LocalDateTime.now());

        when(sessions.findTop200ByOrderByRequestedAtDesc()).thenReturn(List.of(handledByStaff1, unhandled));
        when(sessions.findById(SESSION_ID)).thenReturn(Optional.of(handledByStaff1));
        when(sessions.findById(requestedId)).thenReturn(Optional.of(unhandled));
        when(staffAttendanceService.getActiveShiftElderIds(STAFF1_ID)).thenReturn(Set.of(ELDER_ID));
        when(staffAttendanceService.getActiveShiftElderIds(STAFF2_ID)).thenReturn(Set.of());

        // Staff 1 sees both own handled session and active-shift unhandled session
        mvc.perform(get("/api/v1/voice-support").header("Authorization", staff1Auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        // Staff 2 sees neither session and gets 403 on direct detail access
        mvc.perform(get("/api/v1/voice-support").header("Authorization", staff2Auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        mvc.perform(get("/api/v1/voice-support/" + SESSION_ID).header("Authorization", staff2Auth))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/v1/voice-support/" + requestedId).header("Authorization", staff2Auth))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/v1/voice-support/" + SESSION_ID).header("Authorization", staff1Auth))
                .andExpect(status().isOk());
    }

    private String bearer(String id, UserRole role) {
        return "Bearer " + tokens.issue(new CustomUserDetails(id, "test", role, true, false, null));
    }

    private Staff makeStaff(String id, String code, String name, String phone) {
        Staff s = new Staff();
        s.setId(id);
        s.setStaffCode(code);
        s.setFullName(name);
        s.setPhone(phone);
        s.setPasswordHash("$2a$10$dummy");
        s.setWorkShift(WorkShift.MORNING);
        s.setIsOnlineOnDuty(true);
        s.setAccountStatus(AccountStatus.ACTIVE);
        return s;
    }
}
