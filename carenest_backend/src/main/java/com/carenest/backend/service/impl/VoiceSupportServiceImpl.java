package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.EndVoiceSupportRequest;
import com.carenest.backend.dto.request.RequestVoiceSupportRequest;
import com.carenest.backend.dto.request.SendVoiceSupportMessageRequest;
import com.carenest.backend.dto.request.SosTriggerRequest;
import com.carenest.backend.dto.response.EmergencyAlertResponse;
import com.carenest.backend.dto.response.VoiceSupportMessageResponse;
import com.carenest.backend.dto.response.VoiceSupportSessionResponse;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.entity.VoiceSupportMessage;
import com.carenest.backend.entity.VoiceSupportSession;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.enums.VoiceMessageSenderRole;
import com.carenest.backend.enums.VoiceSupportStatus;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.integration.googlecloud.GoogleCloudSpeechClient;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.repository.VoiceSupportMessageRepository;
import com.carenest.backend.repository.VoiceSupportSessionRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.AlertStreamService;
import com.carenest.backend.service.EmergencyAlertService;
import com.carenest.backend.service.MonitoringShiftService;
import com.carenest.backend.service.StaffAttendanceService;
import org.springframework.beans.factory.annotation.Autowired;
import com.carenest.backend.service.VoiceSupportService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VoiceSupportServiceImpl implements VoiceSupportService {
    private static final List<VoiceSupportStatus> OPEN_STATUSES =
            List.of(VoiceSupportStatus.REQUESTED, VoiceSupportStatus.CONNECTED);
    private static final Path VOICE_UPLOAD_DIR = Paths.get("uploads", "voice-support");
    private static final long MAX_AUDIO_BYTES = 5L * 1024L * 1024L;
    private static final Set<String> ALLOWED_AUDIO_MIMES = Set.of(
            "audio/wav", "audio/x-wav", "audio/wave", "audio/mpeg", "audio/mp3",
            "audio/mp4", "audio/m4a", "audio/aac", "audio/ogg", "audio/webm");

    private final VoiceSupportSessionRepository sessions;
    private final VoiceSupportMessageRepository messages;
    private final ElderRepository elders;
    private final StaffRepository staffs;
    private final UserDataAccess access;
    private final MonitoringShiftService shiftService;
    private final EmergencyAlertService emergencyAlertService;
    private final AlertStreamService streamService;

    @Autowired(required = false)
    private StaffAttendanceService staffAttendanceService;

    @Autowired(required = false)
    private GoogleCloudSpeechClient googleCloudSpeechClient;

    private void requireShiftForElder(CustomUserDetails actor, String elderId) {
        if (staffAttendanceService != null && actor != null && actor.role() == UserRole.STAFF) {
            staffAttendanceService.requireActiveShiftForElder(actor, elderId);
        }
    }

    private Set<String> getActiveElderIdsForStaff(CustomUserDetails actor) {
        if (staffAttendanceService == null || actor == null || actor.role() != UserRole.STAFF) {
            return null;
        }
        return staffAttendanceService.getActiveShiftElderIds(actor.id());
    }

    private boolean canStaffViewSession(CustomUserDetails actor, VoiceSupportSession session, Set<String> activeElderIds) {
        if (session.getHandledByStaff() != null) {
            return session.getHandledByStaff().getId().equals(actor.id());
        }
        return activeElderIds == null || activeElderIds.contains(session.getElder().getId());
    }

    @Override
    public List<VoiceSupportSessionResponse> list(
            CustomUserDetails actor, String elderId, VoiceSupportStatus status) {
        if (elderId != null) {
            access.requireElderAccess(actor, elderId);
            List<VoiceSupportSession> rows = status == null
                    ? sessions.findByElder_IdOrderByRequestedAtDesc(elderId)
                    : sessions.findByElder_IdAndSessionStatusOrderByRequestedAtDesc(elderId, status);
            if (actor.role() == UserRole.STAFF) {
                Set<String> activeElderIds = getActiveElderIdsForStaff(actor);
                rows = rows.stream().filter(s -> canStaffViewSession(actor, s, activeElderIds)).toList();
            }
            return rows.stream().map(s -> toResponse(s, false, false)).toList();
        }
        if (actor.role() == UserRole.FAMILY_MEMBER || actor.role() == UserRole.ELDER) {
            throw new BadRequestException("elderId is required");
        }
        if (actor.role() != UserRole.STAFF && actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }
        List<VoiceSupportSession> rows = status == null
                ? sessions.findTop200ByOrderByRequestedAtDesc()
                : sessions.findTop200BySessionStatusOrderByRequestedAtDesc(status);
        if (actor.role() == UserRole.STAFF) {
            Set<String> activeElderIds = getActiveElderIdsForStaff(actor);
            rows = rows.stream().filter(s -> canStaffViewSession(actor, s, activeElderIds)).toList();
        }
        return rows.stream().map(s -> toResponse(s, false, false)).toList();
    }

    @Override
    public VoiceSupportSessionResponse getActiveForElder(CustomUserDetails actor, String elderId) {
        access.requireElderAccess(actor, elderId);
        return sessions.findFirstByElder_IdAndSessionStatusInOrderByRequestedAtDesc(elderId, OPEN_STATUSES)
                .filter(s -> actor.role() != UserRole.STAFF
                        || canStaffViewSession(actor, s, getActiveElderIdsForStaff(actor)))
                .map(s -> toResponse(s, false, true))
                .orElse(null);
    }

    @Override
    public VoiceSupportSessionResponse getDetail(CustomUserDetails actor, String id) {
        VoiceSupportSession session = sessions.findById(id).orElseThrow(ResourceNotFoundException::new);
        requireSessionAccess(actor, session);
        return toResponse(session, false, true);
    }

    @Override
    @Transactional
    public VoiceSupportSessionResponse requestSupport(
            CustomUserDetails actor, RequestVoiceSupportRequest request) {
        if (actor.role() == UserRole.STAFF) {
            requireShiftForElder(actor, request.elderId());
        } else if (actor.role() != UserRole.MANAGER) {
            access.requireElderAccess(actor, request.elderId());
        }
        Elder elder = elders.findById(request.elderId()).orElseThrow(ResourceNotFoundException::new);

        Optional<VoiceSupportSession> existing =
                sessions.findFirstByElder_IdAndSessionStatusInOrderByRequestedAtDesc(elder.getId(), OPEN_STATUSES);
        if (existing.isPresent()) {
            VoiceSupportSession open = existing.get();
            if (actor.role() == UserRole.STAFF) {
                if (open.getHandledByStaff() != null && !open.getHandledByStaff().getId().equals(actor.id())) {
                    throw new ConflictException("Phiên hỗ trợ đang do nhân viên "
                            + open.getHandledByStaff().getFullName() + " phụ trách.");
                }
                if (open.getHandledByStaff() == null) {
                    Staff staff = staffs.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
                    open.setHandledByStaff(staff);
                    open.setSessionStatus(VoiceSupportStatus.CONNECTED);
                    open.setAcceptedAt(LocalDateTime.now());
                    sessions.save(open);
                }
            }
            return toResponse(open, true, true);
        }

        VoiceSupportSession session = new VoiceSupportSession();
        session.setElder(elder);
        String reason = request.requestReason() == null || request.requestReason().isBlank()
                ? (actor.role() == UserRole.STAFF
                        ? "Nhân viên trực chủ động mở kênh nói trực tiếp tới Đồng hồ sau xác minh SOS."
                        : "Người cao tuổi yêu cầu kết nối giọng nói với nhân viên trực từ Đồng hồ CareNest.")
                : request.requestReason().trim();
        session.setRequestReason(reason);

        if (actor.role() == UserRole.STAFF) {
            Staff staff = staffs.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
            session.setAssignedStaff(staff);
            session.setHandledByStaff(staff);
            session.setSessionStatus(VoiceSupportStatus.CONNECTED);
            session.setAcceptedAt(LocalDateTime.now());
        } else {
            session.setSessionStatus(VoiceSupportStatus.REQUESTED);
            shiftService.findResponsibleStaffForElder(elder.getId()).ifPresent(session::setAssignedStaff);
        }

        VoiceSupportSession saved = sessions.save(session);

        VoiceSupportMessage initialMsg = new VoiceSupportMessage();
        initialMsg.setSession(saved);
        if (actor.role() == UserRole.STAFF) {
            initialMsg.setSenderRole(VoiceMessageSenderRole.SYSTEM);
            initialMsg.setSenderName(saved.getHandledByStaff() != null ? saved.getHandledByStaff().getFullName() : "Staff trực");
        } else {
            initialMsg.setSenderRole(VoiceMessageSenderRole.ELDER);
            initialMsg.setSenderName(elder.getFullName());
        }
        initialMsg.setMessageText(reason);
        messages.save(initialMsg);

        VoiceSupportSessionResponse dto = toResponse(saved, false, true);
        streamService.broadcastCustomEvent("voice.requested", dto);
        return dto;
    }

    /** Staff tiếp nhận phiên hỗ trợ giọng nói trực tiếp từ đồng hồ người cao tuổi (UC-23). */
    @Override
    @Transactional
    public VoiceSupportSessionResponse accept(CustomUserDetails actor, String id) {
        if (actor.role() != UserRole.STAFF) {
            throw new ForbiddenException();
        }
        VoiceSupportSession session = sessions.findById(id).orElseThrow(ResourceNotFoundException::new);
        requireShiftForElder(actor, session.getElder().getId());
        if (!OPEN_STATUSES.contains(session.getSessionStatus())) {
            throw new ConflictException("Phiên hỗ trợ giọng nói đã kết thúc.");
        }
        Staff staff = staffs.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
        if (session.getHandledByStaff() != null && !session.getHandledByStaff().getId().equals(staff.getId())) {
            throw new ConflictException("Phiên hỗ trợ đã được nhân viên "
                    + session.getHandledByStaff().getFullName() + " tiếp nhận.");
        }

        session.setHandledByStaff(staff);
        session.setSessionStatus(VoiceSupportStatus.CONNECTED);
        if (session.getAcceptedAt() == null) {
            session.setAcceptedAt(LocalDateTime.now());
        }
        VoiceSupportSession saved = sessions.save(session);

        VoiceSupportMessage sysMsg = new VoiceSupportMessage();
        sysMsg.setSession(saved);
        sysMsg.setSenderRole(VoiceMessageSenderRole.SYSTEM);
        sysMsg.setSenderName(staff.getFullName());
        sysMsg.setMessageText("Nhân viên " + staff.getFullName() + " đã kết nối kênh giọng nói hỗ trợ.");
        messages.save(sysMsg);

        VoiceSupportSessionResponse dto = toResponse(saved, false, true);
        streamService.broadcastCustomEvent("voice.accepted", dto);
        return dto;
    }

    /** Lưu tin nhắn thoại 2 chiều dạng text transcript trong MySQL (không lưu file audio local) để đồng hồ phát TTS. */
    @Override
    @Transactional
    public VoiceSupportSessionResponse sendMessage(
            CustomUserDetails actor, String id, SendVoiceSupportMessageRequest request) {
        VoiceSupportSession session = sessions.findById(id).orElseThrow(ResourceNotFoundException::new);
        requireSessionAccess(actor, session);
        requireShiftForElder(actor, session.getElder().getId());
        if (!OPEN_STATUSES.contains(session.getSessionStatus())) {
            throw new ConflictException("Phiên hỗ trợ giọng nói đã kết thúc, không thể gửi thêm lời thoại.");
        }

        VoiceMessageSenderRole senderRole;
        String senderName;
        if (actor.role() == UserRole.STAFF) {
            Staff staff = staffs.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
            if (session.getHandledByStaff() != null && !session.getHandledByStaff().getId().equals(staff.getId())) {
                throw new ConflictException("Phiên hỗ trợ đang do nhân viên khác phụ trách.");
            }
            if (session.getHandledByStaff() == null) {
                session.setHandledByStaff(staff);
                session.setSessionStatus(VoiceSupportStatus.CONNECTED);
                session.setAcceptedAt(LocalDateTime.now());
                sessions.save(session);
            }
            senderRole = VoiceMessageSenderRole.STAFF;
            senderName = staff.getFullName();
        } else {
            senderRole = VoiceMessageSenderRole.ELDER;
            senderName = session.getElder().getFullName();
        }

        String msgId = UUID.randomUUID().toString();
        String cleanText = request.messageText().trim();

        VoiceSupportMessage msg = new VoiceSupportMessage();
        msg.setId(msgId);
        msg.setSession(session);
        msg.setSenderRole(senderRole);
        msg.setSenderName(senderName);
        msg.setMessageText(cleanText);
        msg.setAudioDurationSec(request.audioDurationSec());
        if (senderRole == VoiceMessageSenderRole.STAFF) {
            attachGoogleTtsAudio(msg, msgId, cleanText);
        }
        messages.save(msg);

        VoiceSupportSessionResponse dto = toResponse(session, false, true);
        streamService.broadcastCustomEvent("voice.message", dto);
        return dto;
    }

    @Override
    @Transactional
    public VoiceSupportSessionResponse sendVoiceClip(
            CustomUserDetails actor,
            String id,
            MultipartFile audio,
            String messageText,
            Integer audioDurationSec) {
        if (audio == null || audio.isEmpty()) {
            throw new BadRequestException("File âm thanh không được để trống.");
        }
        if (audio.getSize() > MAX_AUDIO_BYTES) {
            throw new BadRequestException("File âm thanh vượt quá giới hạn 5MB.");
        }
        String rawMime = audio.getContentType() == null ? "audio/wav" : audio.getContentType().toLowerCase().split(";")[0].trim();
        if (!ALLOWED_AUDIO_MIMES.contains(rawMime)) {
            throw new BadRequestException("Định dạng âm thanh không được hỗ trợ: " + rawMime);
        }

        VoiceSupportSession session = sessions.findById(id).orElseThrow(ResourceNotFoundException::new);
        requireSessionAccess(actor, session);
        requireShiftForElder(actor, session.getElder().getId());
        if (!OPEN_STATUSES.contains(session.getSessionStatus())) {
            throw new ConflictException("Phiên hỗ trợ giọng nói đã kết thúc, không thể gửi thêm âm thanh.");
        }

        VoiceMessageSenderRole senderRole;
        String senderName;
        if (actor.role() == UserRole.STAFF) {
            Staff staff = staffs.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
            if (session.getHandledByStaff() != null && !session.getHandledByStaff().getId().equals(staff.getId())) {
                throw new ConflictException("Phiên hỗ trợ đang do nhân viên khác phụ trách.");
            }
            if (session.getHandledByStaff() == null) {
                session.setHandledByStaff(staff);
                session.setSessionStatus(VoiceSupportStatus.CONNECTED);
                session.setAcceptedAt(LocalDateTime.now());
                sessions.save(session);
            }
            senderRole = VoiceMessageSenderRole.STAFF;
            senderName = staff.getFullName();
        } else {
            senderRole = VoiceMessageSenderRole.ELDER;
            senderName = session.getElder().getFullName();
        }

        String msgId = UUID.randomUUID().toString();
        String transcript = (messageText != null && !messageText.isBlank()) ? messageText.trim() : "";
        if (transcript.isEmpty() && googleCloudSpeechClient != null) {
            try {
                transcript = googleCloudSpeechClient.speechToText(audio.getBytes(), "vi-VN").trim();
            } catch (IOException ignored) {
                // fallback below
            }
        }
        String cleanText = !transcript.isEmpty()
                ? transcript
                : (senderRole == VoiceMessageSenderRole.STAFF
                        ? "Tin nhắn thoại trực tiếp từ nhân viên " + senderName
                        : "Tin nhắn thoại từ " + senderName);

        VoiceSupportMessage msg = new VoiceSupportMessage();
        msg.setId(msgId);
        msg.setSession(session);
        msg.setSenderRole(senderRole);
        msg.setSenderName(senderName);
        msg.setMessageText(cleanText);
        msg.setAudioDurationSec(audioDurationSec);

        // Không lưu file ghi âm gốc từ Micro; chỉ chuyển text sang giọng Google Cloud TTS (MP3) để đồng hồ phát
        if (senderRole == VoiceMessageSenderRole.STAFF) {
            attachGoogleTtsAudio(msg, msgId, cleanText);
        }
        messages.save(msg);

        VoiceSupportSessionResponse dto = toResponse(session, false, true);
        streamService.broadcastCustomEvent("voice.message", dto);
        return dto;
    }

    private boolean attachGoogleTtsAudio(VoiceSupportMessage msg, String msgId, String text) {
        if (googleCloudSpeechClient == null || text == null || text.isBlank()) {
            return false;
        }
        String b64 = googleCloudSpeechClient.textToSpeechBase64(text, "vi-VN-Neural2-A", 0.95);
        if (b64 == null || b64.isBlank()) {
            return false;
        }
        try {
            byte[] mp3Bytes = Base64.getDecoder().decode(b64);
            if (mp3Bytes.length == 0) {
                return false;
            }
            Files.createDirectories(VOICE_UPLOAD_DIR);
            Path targetPath = VOICE_UPLOAD_DIR.resolve(msgId + ".mp3");
            Files.write(targetPath.toAbsolutePath(), mp3Bytes);
            msg.setAudioStoragePath(targetPath.toString());
            msg.setAudioMimeType("audio/mpeg");
            msg.setAudioSizeBytes(mp3Bytes.length);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    @Override
    public VoiceAudioPayload getMessageAudio(CustomUserDetails actor, String messageId) {
        VoiceSupportMessage msg = messages.findById(messageId).orElseThrow(ResourceNotFoundException::new);
        requireSessionAccess(actor, msg.getSession());
        if (msg.getAudioStoragePath() == null || msg.getAudioStoragePath().isBlank()) {
            throw new ResourceNotFoundException();
        }
        Path path = Paths.get(msg.getAudioStoragePath()).toAbsolutePath().normalize();
        if (!Files.isRegularFile(path)) {
            throw new ResourceNotFoundException();
        }
        String mime = (msg.getAudioMimeType() != null && !msg.getAudioMimeType().isBlank())
                ? msg.getAudioMimeType()
                : "audio/wav";
        return new VoiceAudioPayload(new FileSystemResource(path), mime, path.getFileName().toString());
    }

    /** Kết thúc phiên hỗ trợ giọng nói khi người cao tuổi đã ổn định. */
    @Override
    @Transactional
    public VoiceSupportSessionResponse endSession(
            CustomUserDetails actor, String id, EndVoiceSupportRequest request) {
        VoiceSupportSession session = sessions.findById(id).orElseThrow(ResourceNotFoundException::new);
        requireSessionAccess(actor, session);
        requireShiftForElder(actor, session.getElder().getId());
        if (!OPEN_STATUSES.contains(session.getSessionStatus())) {
            throw new ConflictException("Phiên hỗ trợ giọng nói đã đóng trước đó.");
        }
        if (actor.role() == UserRole.STAFF
                && session.getHandledByStaff() != null
                && !session.getHandledByStaff().getId().equals(actor.id())) {
            throw new ConflictException("Chỉ nhân viên đang phụ trách phiên mới có thể kết thúc.");
        }

        boolean cancelled = request != null && Boolean.TRUE.equals(request.cancelled());
        String note = request != null && request.summaryNote() != null && !request.summaryNote().isBlank()
                ? request.summaryNote().trim()
                : (cancelled ? "Người cao tuổi hủy yêu cầu hỗ trợ giọng nói." : "Đã hỗ trợ xong và kết thúc phiên.");

        session.setSessionStatus(cancelled ? VoiceSupportStatus.CANCELLED : VoiceSupportStatus.COMPLETED);
        session.setSummaryNote(note);
        session.setEndedAt(LocalDateTime.now());
        VoiceSupportSession saved = sessions.save(session);

        VoiceSupportMessage sysMsg = new VoiceSupportMessage();
        sysMsg.setSession(saved);
        sysMsg.setSenderRole(VoiceMessageSenderRole.SYSTEM);
        sysMsg.setSenderName(actor.role() == UserRole.STAFF ? "Nhân viên trực" : session.getElder().getFullName());
        sysMsg.setMessageText(note);
        messages.save(sysMsg);

        VoiceSupportSessionResponse dto = toResponse(saved, false, true);
        streamService.broadcastCustomEvent("voice.ended", dto);
        return dto;
    }

    /** Nâng cấp phiên hỗ trợ giọng nói thành cảnh báo SOS khẩn cấp để Staff điều phối 115. */
    @Override
    @Transactional
    public VoiceSupportSessionResponse escalateToAlert(
            CustomUserDetails actor, String id, EndVoiceSupportRequest request) {
        if (actor.role() != UserRole.STAFF) {
            throw new ForbiddenException();
        }
        VoiceSupportSession session = sessions.findById(id).orElseThrow(ResourceNotFoundException::new);
        requireShiftForElder(actor, session.getElder().getId());
        if (!OPEN_STATUSES.contains(session.getSessionStatus())) {
            throw new ConflictException("Phiên hỗ trợ đã kết thúc, không thể chuyển khẩn cấp.");
        }
        Staff staff = staffs.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
        if (session.getHandledByStaff() != null && !session.getHandledByStaff().getId().equals(staff.getId())) {
            throw new ConflictException("Phiên hỗ trợ đang do nhân viên khác phụ trách.");
        }

        String note = request != null && request.summaryNote() != null && !request.summaryNote().isBlank()
                ? request.summaryNote().trim()
                : "Chuyển khẩn cấp từ phiên hỗ trợ giọng nói: " + session.getRequestReason();

        EmergencyAlertResponse createdAlert = emergencyAlertService.triggerSos(
                actor,
                new SosTriggerRequest(
                        session.getElder().getId(),
                        AlertTriggerSource.WATCH_SOS,
                        false,
                        true,
                        true,
                        note));

        session.setHandledByStaff(staff);
        session.setSessionStatus(VoiceSupportStatus.ESCALATED);
        session.setSummaryNote(note);
        session.setEscalatedAlertId(createdAlert.id());
        session.setEndedAt(LocalDateTime.now());
        VoiceSupportSession saved = sessions.save(session);

        VoiceSupportMessage sysMsg = new VoiceSupportMessage();
        sysMsg.setSession(saved);
        sysMsg.setSenderRole(VoiceMessageSenderRole.SYSTEM);
        sysMsg.setSenderName(staff.getFullName());
        sysMsg.setMessageText("Đã chuyển thành Cảnh báo khẩn cấp SOS để điều phối 115.");
        messages.save(sysMsg);

        VoiceSupportSessionResponse dto = toResponse(saved, false, true);
        streamService.broadcastCustomEvent("voice.ended", dto);
        return dto;
    }

    private void requireSessionAccess(CustomUserDetails actor, VoiceSupportSession session) {
        if (actor.role() == UserRole.MANAGER) {
            return;
        }
        if (actor.role() == UserRole.STAFF) {
            if (!canStaffViewSession(actor, session, getActiveElderIdsForStaff(actor))) {
                throw new ForbiddenException("Phiên hỗ trợ giọng nói này không thuộc ca trực hoặc không do bạn phụ trách.");
            }
            return;
        }
        access.requireElderAccess(actor, session.getElder().getId());
    }

    private String extensionForMime(String mime) {
        return switch (mime) {
            case "audio/mpeg", "audio/mp3" -> ".mp3";
            case "audio/mp4", "audio/m4a", "audio/aac" -> ".m4a";
            case "audio/ogg" -> ".ogg";
            case "audio/webm" -> ".webm";
            default -> ".wav";
        };
    }

    private VoiceSupportSessionResponse toResponse(
            VoiceSupportSession s, boolean deduplicated, boolean includeMessages) {
        Elder elder = s.getElder();
        FamilyMember family = elder.getFamilyMember();
        List<VoiceSupportMessageResponse> msgDtos = includeMessages
                ? messages.findBySession_IdOrderByCreatedAtAsc(s.getId()).stream()
                        .map(m -> {
                            boolean hasAudio = m.getAudioStoragePath() != null && !m.getAudioStoragePath().isBlank();
                            return new VoiceSupportMessageResponse(
                                    m.getId(),
                                    s.getId(),
                                    m.getSenderRole(),
                                    m.getSenderName(),
                                    m.getMessageText(),
                                    m.getAudioDurationSec(),
                                    hasAudio,
                                    m.getAudioMimeType(),
                                    hasAudio ? "/api/v1/voice-support/messages/" + m.getId() + "/audio" : null,
                                    m.getCreatedAt());
                        })
                        .toList()
                : List.of();
        return new VoiceSupportSessionResponse(
                s.getId(),
                elder.getId(),
                elder.getFullName(),
                elder.getHomeAddress(),
                elder.getMedicalHistoryNotes(),
                family != null ? family.getFullName() : null,
                family != null ? family.getPhone() : null,
                s.getAssignedStaff() != null ? s.getAssignedStaff().getId() : null,
                s.getAssignedStaff() != null ? s.getAssignedStaff().getFullName() : null,
                s.getHandledByStaff() != null ? s.getHandledByStaff().getId() : null,
                s.getHandledByStaff() != null ? s.getHandledByStaff().getFullName() : null,
                s.getSessionStatus(),
                s.getRequestReason(),
                s.getSummaryNote(),
                s.getEscalatedAlertId(),
                deduplicated,
                s.getRequestedAt(),
                s.getAcceptedAt(),
                s.getEndedAt(),
                msgDtos);
    }
}
