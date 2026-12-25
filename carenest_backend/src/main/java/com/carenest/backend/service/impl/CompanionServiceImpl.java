package com.carenest.backend.service.impl;

import com.carenest.backend.ai.CompanionAction;
import com.carenest.backend.ai.CompanionIntent;
import com.carenest.backend.ai.CompanionResponseGuardrail;
import com.carenest.backend.ai.CompanionSafetyClassifier;
import com.carenest.backend.ai.CompanionSeverity;
import com.carenest.backend.ai.FewShotDatasetLoader;
import com.carenest.backend.ai.VoiceCareRequestParser;
import com.carenest.backend.dto.LocationPoint;
import com.carenest.backend.dto.response.CompanionSessionResponse;
import com.carenest.backend.dto.response.CompanionSettingResponse;
import com.carenest.backend.dto.response.PromptTemplateResponse;
import com.carenest.backend.dto.response.VoiceProfileResponse;
import com.carenest.backend.dto.response.WatchTurnResponse;
import com.carenest.backend.entity.AiCompanionSession;
import com.carenest.backend.entity.AiCompanionSetting;
import com.carenest.backend.entity.AiConversationTurn;
import com.carenest.backend.entity.AiPromptTemplate;
import com.carenest.backend.entity.AiVoiceProfile;
import com.carenest.backend.entity.CatalogService;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.EmergencyAlert;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Manager;
import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.entity.VitalRecord;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.AlertSeverity;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.enums.BookingPaymentMethod;
import com.carenest.backend.enums.Gender;
import com.carenest.backend.enums.ServiceRequestStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.integration.gemini.GeminiClient;
import com.carenest.backend.integration.googlecloud.GoogleCloudSpeechClient;
import com.carenest.backend.integration.weather.WeatherService;
import com.carenest.backend.repository.AiCompanionSessionRepository;
import com.carenest.backend.repository.AiCompanionSettingRepository;
import com.carenest.backend.repository.AiConversationTurnRepository;
import com.carenest.backend.repository.AiPromptTemplateRepository;
import com.carenest.backend.repository.AiVoiceProfileRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.EmergencyAlertRepository;
import com.carenest.backend.repository.ManagerRepository;
import com.carenest.backend.repository.ServiceRequestRepository;
import com.carenest.backend.repository.CatalogServiceRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.repository.VitalRecordRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.AlertStreamService;
import com.carenest.backend.service.CareBookingService;
import com.carenest.backend.service.CompanionService;
import com.carenest.backend.service.HospitalMonitoringConfigService;
import com.carenest.backend.service.MonitoringShiftService;
import java.sql.Timestamp;
import java.text.NumberFormat;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CompanionServiceImpl implements CompanionService {
    private static final String INTENT_BOOKING_AWAITING = "DAT_DICH_VU_CHO_BO_SUNG";
    private static final String INTENT_BOOKING_AWAITING_PAYMENT = "DAT_DICH_VU_CHO_THANH_TOAN";
    private static final Set<String> MALE_HONORIFICS = Set.of(
            "bố", "ba", "cha", "ông", "chú", "cậu", "bác trai");
    private static final Set<String> FEMALE_HONORIFICS = Set.of(
            "mẹ", "má", "u", "bà", "cô", "dì", "bác gái");

    private final AiCompanionSettingRepository settings;
    private final AiPromptTemplateRepository templates;
    private final AiVoiceProfileRepository voices;
    private final AiCompanionSessionRepository sessions;
    private final AiConversationTurnRepository turns;
    private final ElderRepository elders;
    private final SmartwatchRepository smartwatches;
    private final VitalRecordRepository vitalRecords;
    private final EmergencyAlertRepository emergencyAlerts;
    private final ServiceRequestRepository serviceRequests;
    private final CatalogServiceRepository catalog;
    private final UserDataAccess access;
    private final GeminiClient geminiClient;
    private final GoogleCloudSpeechClient speechClient;
    private final CompanionSafetyClassifier safetyClassifier;
    private final FewShotDatasetLoader fewShotLoader;
    private final CompanionResponseGuardrail responseGuardrail;
    private final VoiceCareRequestParser careRequestParser;

    @Autowired(required = false)
    private WeatherService weatherService;

    @Autowired(required = false)
    private HospitalMonitoringConfigService monitoringConfigService;

    @Autowired(required = false)
    private MonitoringShiftService monitoringShiftService;

    @Autowired(required = false)
    private AlertStreamService alertStreamService;

    @Autowired(required = false)
    private ManagerRepository managers;

    @Autowired(required = false)
    private CareLocationStore careLocations;

    @Autowired(required = false)
    private ApplicationEventPublisher events;

    @Autowired(required = false)
    private JdbcTemplate jdbc;

    void setWeatherService(WeatherService weatherService) {
        this.weatherService = weatherService;
    }

    @Override
    @Transactional
    public CompanionSettingResponse getSettings(CustomUserDetails actor, String elderId) {
        access.requireElderAccess(actor, elderId);
        return toSettingResponse(getOrCreateDefaultSetting(elderId, actor));
    }

    @Override
    public List<CompanionSessionResponse> listSessions(CustomUserDetails actor, String elderId) {
        access.requireElderAccess(actor, elderId);
        return sessions.findByElderIdOrderByStartedAtDesc(elderId).stream()
                .map(CompanionServiceImpl::toSessionResponse)
                .toList();
    }

    @Override
    @Transactional
    public CompanionSessionResponse startSession(
            CustomUserDetails actor, String elderId, String smartwatchId, String triggerType) {
        access.requireElderAccess(actor, elderId);
        String resolvedWatchId = resolveOwnedSmartwatchId(elderId, smartwatchId);
        AiCompanionSetting setting = getOrCreateDefaultSetting(elderId, actor);

        AiCompanionSession session = new AiCompanionSession();
        session.setElderId(elderId);
        session.setSmartwatchId(resolvedWatchId);
        session.setTriggerType((triggerType != null && !triggerType.isBlank()) ? triggerType.trim() : "MANUAL_PTT");
        session.setAppliedTemplateId(setting.getPromptTemplateId());
        session.setAppliedConfigVersion(setting.getConfigVersion());
        return toSessionResponse(sessions.save(session));
    }

    @Override
    @Transactional
    public WatchTurnResponse processVoiceTurn(
            CustomUserDetails actor, String sessionId, byte[] audioBytes, String textOverride, boolean forceSos) {
        long startedAtMs = System.currentTimeMillis();
        AiCompanionSession session = sessions.findById(sessionId)
                .orElseThrow(ResourceNotFoundException::new);
        access.requireElderAccess(actor, session.getElderId());
        if ("COMPLETED".equals(session.getStatus())) {
            throw new BadRequestException();
        }

        AiCompanionSetting setting = getOrCreateDefaultSetting(session.getElderId(), actor);
        AiVoiceProfile voice = voices.findById(setting.getVoiceProfileId())
                .orElseThrow(ResourceNotFoundException::new);
        AiPromptTemplate template = templates.findById(setting.getPromptTemplateId())
                .orElseThrow(ResourceNotFoundException::new);

        String elderText = (textOverride != null && !textOverride.isBlank())
                ? textOverride.trim()
                : resolveAudioTranscript(audioBytes, voice.getLanguageCode());
        if (forceSos && elderText.isBlank()) {
            elderText = "Tôi khó chịu";
        }
        if (elderText.isBlank()) {
            String retryMsg = "Dạ, " + setting.getAiSelfPronoun().toLowerCase() + " chưa nghe rõ lắm, "
                    + setting.getElderHonorific().toLowerCase() + " nói lại giúp với nhé.";
            String retryAudio = speechClient.textToSpeechBase64(
                    retryMsg, voice.getProviderVoiceId(), setting.getSpeechRate().doubleValue());
            int latency = (int) (System.currentTimeMillis() - startedAtMs);
            return new WatchTurnResponse("", retryMsg, retryAudio, false, "", latency);
        }

        int nextIdx = session.getTurnCount() + 1;
        List<AiConversationTurn> priorTurns = turns.findBySessionIdOrderByTurnIndexAsc(sessionId);
        VitalRecord latestVital = fetchLatestVital(session.getElderId());
        var elderMonitoringCfg = monitoringConfigService != null
                ? monitoringConfigService.resolveElderConfigInternal(session.getElderId())
                : null;
        List<String> dynamicKeywords = elderMonitoringCfg != null
                ? elderMonitoringCfg.effectiveSosKeywords()
                : List.of();
        CompanionSafetyClassifier.ClassificationResult classification = safetyClassifier.classify(
                elderText,
                latestVital == null ? null : latestVital.getHeartRate(),
                latestVital == null ? null : latestVital.getSpo2(),
                forceSos,
                dynamicKeywords);
        boolean shouldEscalate = forceSos
                || (classification.severity() == CompanionSeverity.L3
                        && Boolean.TRUE.equals(setting.getAutoEscalateDistress()));

        LocalDateTime nowVn = LocalDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        VoiceCareRequestParser.ParsedDraftCommand currentBookingCmd = careRequestParser.parse(elderText, nowVn);
        boolean awaitingPaymentChoice = isAwaitingPaymentChoice(priorTurns);
        boolean awaitingBookingFollowUp = isAwaitingBookingDetails(priorTurns);
        VoiceCareRequestParser.PaymentChoice turnPaymentChoice =
                careRequestParser.detectPaymentChoice(elderText, awaitingPaymentChoice);
        boolean handleAsBooking = !shouldEscalate && isBookingTurn(
                classification.intent(), currentBookingCmd, awaitingBookingFollowUp,
                awaitingPaymentChoice, turnPaymentChoice);

        AiConversationTurn elderTurn = new AiConversationTurn();
        elderTurn.setSessionId(sessionId);
        elderTurn.setTurnIndex(nextIdx);
        elderTurn.setSpeaker("ELDERLY");
        elderTurn.setTranscriptText(elderText);
        elderTurn.setDetectedIntent(handleAsBooking
                ? CompanionIntent.DAT_DICH_VU.code()
                : classification.intent().code());
        elderTurn.setSafetyFlag(shouldEscalate
                ? "CRITICAL_SOS"
                : classification.severity().name() + ":" + classification.intent().code());
        turns.save(elderTurn);

        String replyText;
        String assistantIntentTag = classification.intent().code();
        String bookingActionCode = null;
        String alertId = "";
        if (shouldEscalate) {
            if (classification.psychologicalCrisis()) {
                replyText = setting.getElderHonorific() + " ơi, " + setting.getAiSelfPronoun().toLowerCase()
                        + " đang ở đây nghe " + setting.getElderHonorific().toLowerCase() + " nói đây. "
                        + setting.getAiSelfPronoun() + " cũng đang báo ngay cho con cháu để gọi cho "
                        + setting.getElderHonorific().toLowerCase() + " nhé.";
            } else if (elderMonitoringCfg != null
                    && elderMonitoringCfg.sosAckSpeech() != null
                    && !elderMonitoringCfg.sosAckSpeech().isBlank()) {
                replyText = elderMonitoringCfg.sosAckSpeech();
            } else {
                replyText = setting.getElderHonorific() + " ơi bình tĩnh ngồi yên tại chỗ nhé! "
                        + setting.getAiSelfPronoun()
                        + " đã gửi cảnh báo khẩn cấp cho người thân và đội trực CareNest ngay bây giờ rồi ạ.";
            }
            alertId = createEmergencyAlert(session.getElderId(), session.getSmartwatchId(),
                    "Từ hội thoại AI (" + classification.intent().code() + "): " + elderText);
            session.setSafetyEscalated(true);
            session.setEmergencyAlertId(alertId);
            session.setStatus("ESCALATED");
        } else if (handleAsBooking) {
            DraftTurnOutcome outcome = handleVoiceCareRequestDraft(
                    session, setting, priorTurns, awaitingBookingFollowUp, awaitingPaymentChoice,
                    turnPaymentChoice, elderText, nowVn);
            replyText = outcome.replyText();
            assistantIntentTag = outcome.intentTag();
            bookingActionCode = outcome.actionCode();
        } else if (classification.intent() == CompanionIntent.NHAC_THUOC) {
            replyText = "CareNest đã ngừng tính năng nhắc thuốc tự động ạ.";
        } else {
            FewShotDatasetLoader.ReplyStyle replyStyle = buildReplyStyle(setting, voice, session.getElderId());
            Optional<WeatherService.WeatherSnapshot> liveWeather =
                    resolveWeatherForTurn(classification.intent(), session.getElderId(), elderText);
            String assembledPrompt = assemblePrompt(template, setting, session.getElderId(),
                    latestVital, classification, elderText, replyStyle, liveWeather);
            String rawReply = geminiClient.generateReply(assembledPrompt, elderText, template.getModelName());
            if (rawReply == null || rawReply.isBlank() || GeminiClient.isFallbackReply(rawReply)) {
                if (liveWeather.isPresent()) {
                    rawReply = liveWeather.get().formatFallbackReply(
                            setting.getElderHonorific(), setting.getAiSelfPronoun());
                } else {
                    rawReply = fewShotLoader.findBestReply(
                            classification.intent(),
                            classification.severity(),
                            elderText,
                            replyStyle)
                            .orElse(rawReply != null && !rawReply.isBlank()
                                    ? rawReply
                                    : GeminiClient.FALLBACK_UNAVAILABLE);
                }
            }
            replyText = responseGuardrail.sanitize(rawReply, setting.getElderHonorific(), setting.getAiSelfPronoun());
        }

        String audioBase64 = speechClient.textToSpeechBase64(
                replyText, voice.getProviderVoiceId(), setting.getSpeechRate().doubleValue());
        int latency = (int) (System.currentTimeMillis() - startedAtMs);

        AiConversationTurn aiTurn = new AiConversationTurn();
        aiTurn.setSessionId(sessionId);
        aiTurn.setTurnIndex(nextIdx + 1);
        aiTurn.setSpeaker("ASSISTANT");
        aiTurn.setTranscriptText(replyText);
        aiTurn.setDetectedIntent(assistantIntentTag);
        aiTurn.setTotalLatencyMs(latency);
        turns.save(aiTurn);

        session.setTurnCount(nextIdx + 1);
        sessions.save(session);

        syncSmartwatchConversationNote(session.getElderId(), elderText, replyText);

        return new WatchTurnResponse(
                elderText,
                replyText,
                audioBase64,
                shouldEscalate,
                alertId,
                latency,
                handleAsBooking ? CompanionIntent.DAT_DICH_VU.code() : classification.intent().code(),
                classification.severity().name(),
                handleAsBooking
                        ? (bookingActionCode != null
                                ? bookingActionCode
                                : (currentBookingCmd.operation() == VoiceCareRequestParser.Operation.CANCEL
                                        ? CompanionAction.CREATE_CANCEL_DRAFT.code()
                                        : CompanionAction.CREATE_BOOKING_DRAFT.code()))
                        : classification.action().code());
    }

    @Override
    public String transcribeWatchAudio(CustomUserDetails actor, byte[] audioBytes) {
        if (actor == null) {
            throw new BadRequestException();
        }
        return resolveAudioTranscript(audioBytes, "vi-VN");
    }

    private String resolveAudioTranscript(byte[] audioBytes, String languageCode) {
        if (audioBytes == null || audioBytes.length == 0) {
            return "";
        }
        String sttText = speechClient.speechToText(audioBytes, languageCode);
        if (sttText != null && !sttText.isBlank()) {
            return sttText.trim();
        }
        String geminiText = geminiClient.transcribeAudio(audioBytes, "audio/wav", languageCode);
        return geminiText != null ? geminiText.trim() : "";
    }

    @Override
    @Transactional
    public CompanionSessionResponse endSession(CustomUserDetails actor, String sessionId) {
        AiCompanionSession session = sessions.findById(sessionId)
                .orElseThrow(ResourceNotFoundException::new);
        access.requireElderAccess(actor, session.getElderId());
        if ("ACTIVE".equals(session.getStatus())) {
            session.setStatus("COMPLETED");
        }
        session.setEndedAt(LocalDateTime.now());
        return toSessionResponse(sessions.save(session));
    }

    private AiCompanionSetting getOrCreateDefaultSetting(String elderId, CustomUserDetails actor) {
        Elder elder = elders.findById(elderId).orElse(null);
        return settings.findByElderId(elderId).map(existing -> {
            if (elder != null && isHonorificMismatched(elder, existing.getElderHonorific())) {
                existing.setElderHonorific(defaultHonorificFor(elder));
                return settings.save(existing);
            }
            return existing;
        }).orElseGet(() -> {
            AiPromptTemplate defaultTpl = templates.findFirstByIsDefaultTrueAndStatus("PUBLISHED")
                    .orElseThrow(ResourceNotFoundException::new);
            AiVoiceProfile defaultVoice = voices.findByIsActiveTrue().stream().findFirst()
                    .orElseThrow(ResourceNotFoundException::new);
            AiCompanionSetting created = new AiCompanionSetting();
            created.setElderId(elderId);
            created.setPromptTemplateId(defaultTpl.getId());
            created.setVoiceProfileId(defaultVoice.getId());
            created.setElderHonorific(defaultHonorificFor(elder));
            if (actor.role() == UserRole.FAMILY_MEMBER) {
                created.setUpdatedByFamilyId(actor.id());
            }
            return settings.save(created);
        });
    }

    /** Trả về danh xưng mặc định theo giới tính người cao tuổi (Nữ -> Mẹ, Nam -> Bố, khác -> Bác). */
    private static String defaultHonorificFor(Elder elder) {
        if (elder == null || elder.getGender() == null) {
            return "Bác";
        }
        return switch (elder.getGender()) {
            case FEMALE -> "Mẹ";
            case MALE -> "Bố";
            case OTHER -> "Bác";
        };
    }

    /** Kiểm tra danh xưng có bị ngược giới tính của người cao tuổi hay không. */
    private static boolean isHonorificMismatched(Elder elder, String honorific) {
        if (elder == null || elder.getGender() == null || honorific == null || honorific.isBlank()) {
            return false;
        }
        String normalized = honorific.trim().toLowerCase(Locale.ROOT);
        if (elder.getGender() == Gender.FEMALE && MALE_HONORIFICS.contains(normalized)) {
            return true;
        }
        return elder.getGender() == Gender.MALE && FEMALE_HONORIFICS.contains(normalized);
    }

    private String resolveOwnedSmartwatchId(String elderId, String smartwatchId) {
        if (smartwatchId != null && !smartwatchId.isBlank()) {
            Smartwatch watch = smartwatches.findById(smartwatchId)
                    .orElseThrow(ResourceNotFoundException::new);
            if (!watch.getElder().getId().equals(elderId)) {
                throw new ForbiddenException();
            }
            return watch.getId();
        }
        return smartwatches.findByElder_Id(elderId).map(Smartwatch::getId).orElse(null);
    }

    private VitalRecord fetchLatestVital(String elderId) {
        var page = vitalRecords.findByElder_IdOrderByMeasuredAtDesc(elderId, PageRequest.of(0, 1));
        if (page == null || page.getContent().isEmpty()) {
            return null;
        }
        return page.getContent().getFirst();
    }

    private Optional<WeatherService.WeatherSnapshot> resolveWeatherForTurn(
            CompanionIntent intent, String elderId, String elderText) {
        if (intent != CompanionIntent.THOI_TIET || weatherService == null) {
            return Optional.empty();
        }
        Elder elder = elders.findById(elderId).orElse(null);
        return weatherService.getCurrentWeather(elder, elderText);
    }

    private String assemblePrompt(
            AiPromptTemplate template,
            AiCompanionSetting setting,
            String elderId,
            VitalRecord latestVital,
            CompanionSafetyClassifier.ClassificationResult classification,
            String elderText,
            FewShotDatasetLoader.ReplyStyle replyStyle,
            Optional<WeatherService.WeatherSnapshot> liveWeather) {
        String healthSnapshot = latestVital == null
                ? "Chưa có dữ liệu đo mới"
                : "Nhịp tim " + latestVital.getHeartRate() + " bpm, SpO2 " + latestVital.getSpo2() + "%";

        String smartwatchContext = smartwatches.findByElder_Id(elderId)
                .map(watch -> "\n[Cấu hình đồng hồ] Vai trò: " + watch.getCompanionRoleTitle()
                        + ", Ghi nhớ gần đây: " + (watch.getLastConversationNote() != null ? watch.getLastConversationNote() : "Chưa có"))
                .orElse("");

        String weatherContext = liveWeather
                .map(WeatherService.WeatherSnapshot::toPromptBlock)
                .orElse("");

        String prompt = template.getSystemPrompt()
                .replace("{{companion_name}}", setting.getCompanionName())
                .replace("{{ai_self_pronoun}}", setting.getAiSelfPronoun())
                .replace("{{elder_honorific}}", setting.getElderHonorific())
                .replace("{{elder_name}}", setting.getElderHonorific())
                .replace("{{family_instructions}}", setting.getCustomFamilyInstructions() != null
                        ? setting.getCustomFamilyInstructions() : "")
                .replace("{{health_snapshot}}", healthSnapshot);

        String fewShotBlock = fewShotLoader.formatAsPromptBlock(
                classification.intent(), elderText, 3, replyStyle);
        String styleRules = "\n\n[QUY TẮC TRÒ CHUYỆN THÂN MẬT]\n"
                + "- Tối đa 2 câu, khoảng 25 từ mỗi lượt. Mỗi lượt chỉ hỏi 1 câu mở.\n"
                + "- Đồng cảm trước, hỏi sau. Không giảng đạo, không dùng thuật ngữ y khoa.\n"
                + "- Không chẩn đoán bệnh, không kê/đổi thuốc. Nếu được hỏi, nói rõ mình là trợ lý AI.\n"
                + "- Luôn nói giờ bằng tiếng Việt thuần Việt (ví dụ: 8 giờ sáng, 2 giờ chiều, 7 giờ tối), tuyệt đối KHÔNG dùng AM, PM.\n"
                + "- Intent nhận diện: " + classification.intent().code()
                + " | Mức độ: " + classification.severity().name() + ".";

        return prompt + smartwatchContext + weatherContext + styleRules + fewShotBlock
                + "\n\n[SAFETY GUARDRAILS]\n" + template.getSafetyGuardrails();
    }

    private FewShotDatasetLoader.ReplyStyle buildReplyStyle(
            AiCompanionSetting setting, AiVoiceProfile voice, String elderId) {
        String childName = resolveChildName(elderId);
        String particle = (voice != null && "SOUTH".equalsIgnoreCase(voice.getRegion())) ? "nha" : "nhé";
        return new FewShotDatasetLoader.ReplyStyle(
                setting.getAiSelfPronoun(),
                setting.getElderHonorific(),
                childName,
                particle);
    }

    private String resolveChildName(String elderId) {
        return elders.findById(elderId)
                .map(Elder::primaryGuardian)
                .map(FamilyMember::getFullName)
                .map(String::trim)
                .filter(name -> !name.isEmpty())
                .map(name -> {
                    String[] parts = name.split("\\s+");
                    return parts[parts.length - 1];
                })
                .orElse("");
    }

    private void syncSmartwatchConversationNote(String elderId, String elderText, String replyText) {
        smartwatches.findByElder_Id(elderId).ifPresent(watch -> {
            watch.setLastConversationNote("Elder: " + elderText + " | AI: " + replyText);
            watch.setLastSyncAt(LocalDateTime.now());
            smartwatches.save(watch);
        });
    }

    private record DraftTurnOutcome(String replyText, String intentTag, String actionCode) {
        DraftTurnOutcome(String replyText, String intentTag) {
            this(replyText, intentTag, null);
        }
    }

    private record MergedBookingSlots(
            String serviceName,
            LocalDateTime requestedTime,
            Integer durationMinutes,
            String workloadSummary,
            VoiceCareRequestParser.PaymentChoice paymentChoice,
            String combinedTranscript) {}

    private static boolean isAwaitingBookingDetails(List<AiConversationTurn> priorTurns) {
        if (priorTurns == null || priorTurns.isEmpty()) {
            return false;
        }
        for (int i = priorTurns.size() - 1; i >= 0; i--) {
            AiConversationTurn turn = priorTurns.get(i);
            if ("ASSISTANT".equals(turn.getSpeaker())) {
                return INTENT_BOOKING_AWAITING.equals(turn.getDetectedIntent())
                        || INTENT_BOOKING_AWAITING_PAYMENT.equals(turn.getDetectedIntent());
            }
        }
        return false;
    }

    private static boolean isAwaitingPaymentChoice(List<AiConversationTurn> priorTurns) {
        if (priorTurns == null || priorTurns.isEmpty()) {
            return false;
        }
        for (int i = priorTurns.size() - 1; i >= 0; i--) {
            AiConversationTurn turn = priorTurns.get(i);
            if ("ASSISTANT".equals(turn.getSpeaker())) {
                return INTENT_BOOKING_AWAITING_PAYMENT.equals(turn.getDetectedIntent());
            }
        }
        return false;
    }

    private static boolean isBookingTurn(
            CompanionIntent intent,
            VoiceCareRequestParser.ParsedDraftCommand cmd,
            boolean awaitingBookingFollowUp,
            boolean awaitingPaymentChoice,
            VoiceCareRequestParser.PaymentChoice turnPaymentChoice) {
        if (intent == CompanionIntent.DAT_DICH_VU) {
            return cmd.operation() != VoiceCareRequestParser.Operation.INQUIRY;
        }
        if (!awaitingBookingFollowUp) {
            return false;
        }
        if (cmd.operation() == VoiceCareRequestParser.Operation.CANCEL) {
            return true;
        }
        if (turnPaymentChoice != VoiceCareRequestParser.PaymentChoice.UNSPECIFIED) {
            return true;
        }
        if (awaitingPaymentChoice
                && (intent == CompanionIntent.TRO_CHUYEN_CHUNG || intent == CompanionIntent.CHAO_HOI)) {
            return true;
        }
        return cmd.hasExplicitService()
                || cmd.hasExplicitTime()
                || cmd.hasExplicitDuration()
                || cmd.hasWorkload();
    }

    private MergedBookingSlots mergeBookingSlots(
            List<AiConversationTurn> priorTurns,
            String currentUtterance,
            LocalDateTime now,
            boolean includePriorBookingTurns,
            VoiceCareRequestParser.PaymentChoice currentTurnPaymentChoice) {
        List<String> elderUtterances = new ArrayList<>();
        if (includePriorBookingTurns && priorTurns != null && !priorTurns.isEmpty()) {
            List<String> reversed = new ArrayList<>();
            boolean seenPendingAssistant = false;
            for (int i = priorTurns.size() - 1; i >= 0; i--) {
                AiConversationTurn turn = priorTurns.get(i);
                if ("ASSISTANT".equals(turn.getSpeaker())) {
                    if (INTENT_BOOKING_AWAITING.equals(turn.getDetectedIntent())
                            || INTENT_BOOKING_AWAITING_PAYMENT.equals(turn.getDetectedIntent())) {
                        seenPendingAssistant = true;
                        continue;
                    }
                    break;
                }
                if ("ELDERLY".equals(turn.getSpeaker()) && seenPendingAssistant && turn.getTranscriptText() != null) {
                    reversed.add(turn.getTranscriptText());
                }
            }
            for (int i = reversed.size() - 1; i >= 0; i--) {
                elderUtterances.add(reversed.get(i));
            }
        }
        elderUtterances.add(currentUtterance);

        VoiceCareRequestParser.ParsedDraftCommand merged = careRequestParser.parseConversation(elderUtterances, now);
        String serviceName = merged.hasExplicitService() ? merged.serviceName() : null;
        LocalDateTime requestedTime = merged.hasExplicitTime() ? merged.requestedTime() : null;
        Integer durationMinutes = merged.hasExplicitDuration() ? merged.durationMinutes() : null;
        String mergedWorkload = merged.hasWorkload() ? merged.workloadSummary() : null;
        VoiceCareRequestParser.PaymentChoice paymentChoice =
                (currentTurnPaymentChoice != null
                        && currentTurnPaymentChoice != VoiceCareRequestParser.PaymentChoice.UNSPECIFIED)
                        ? currentTurnPaymentChoice
                        : merged.paymentChoice();
        String combinedTranscript = String.join(" | ", elderUtterances);
        return new MergedBookingSlots(serviceName, requestedTime, durationMinutes, mergedWorkload,
                paymentChoice, combinedTranscript);
    }

    private DraftTurnOutcome handleVoiceCareRequestDraft(
            AiCompanionSession session,
            AiCompanionSetting setting,
            List<AiConversationTurn> priorTurns,
            boolean awaitingBookingFollowUp,
            boolean awaitingPaymentChoice,
            VoiceCareRequestParser.PaymentChoice turnPaymentChoice,
            String elderText,
            LocalDateTime now) {
        VoiceCareRequestParser.ParsedDraftCommand cmd = careRequestParser.parse(elderText, now);
        String aiSelf = setting.getAiSelfPronoun().toLowerCase();
        String elderTitle = setting.getElderHonorific().toLowerCase();

        var existingDraft = serviceRequests.findFirstByElder_IdAndStatusOrderByCreatedAtDesc(
                session.getElderId(), ServiceRequestStatus.DRAFT_WAITING_FAMILY);

        if (cmd.operation() == VoiceCareRequestParser.Operation.CANCEL) {
            if (awaitingBookingFollowUp) {
                return new DraftTurnOutcome(
                        "Dạ " + aiSelf + " đã dừng đặt lịch giúp " + elderTitle + " rồi ạ.",
                        CompanionIntent.DAT_DICH_VU.code());
            }
            if (existingDraft.isPresent()) {
                ServiceRequest draft = existingDraft.get();
                String name = draft.getServiceName();
                serviceRequests.delete(draft);
                return new DraftTurnOutcome(
                        "Dạ " + aiSelf + " đã hủy lịch " + name + " giúp " + elderTitle + " rồi ạ.",
                        CompanionIntent.DAT_DICH_VU.code());
            }
            return new DraftTurnOutcome(
                    "Dạ hiện chưa có lịch nào đang chờ, " + elderTitle + " yên tâm nhé.",
                    CompanionIntent.DAT_DICH_VU.code());
        }

        if (!awaitingBookingFollowUp && cmd.operation() == VoiceCareRequestParser.Operation.REVISE
                && existingDraft.isPresent()) {
            return handleDraftRevision(existingDraft.get(), cmd, turnPaymentChoice, setting, elderText, now,
                    aiSelf, elderTitle);
        }

        MergedBookingSlots slots = mergeBookingSlots(
                priorTurns, elderText, now, awaitingBookingFollowUp, turnPaymentChoice);
        if (slots.serviceName() == null) {
            return new DraftTurnOutcome(
                    "Dạ " + elderTitle + " muốn đặt dịch vụ nào ạ? Ví dụ: dọn dẹp nhà cửa, nấu ăn, tắm rửa hoặc đi khám bệnh.",
                    INTENT_BOOKING_AWAITING);
        }

        CatalogService service = catalog.resolveRequestService(slots.serviceName()).orElse(null);
        if (service == null || service.getPriceVnd() <= 0) {
            return new DraftTurnOutcome(
                    "Dạ dịch vụ " + slots.serviceName() + " hiện chưa sẵn sàng trong danh mục đặt lịch. "
                            + setting.getElderHonorific() + " chọn giúp " + aiSelf + " dịch vụ khác như dọn dẹp, nấu ăn hoặc tắm rửa nhé.",
                    INTENT_BOOKING_AWAITING);
        }

        boolean pastExplicitTime = slots.requestedTime() != null && !slots.requestedTime().isAfter(now);
        boolean missingTime = slots.requestedTime() == null || pastExplicitTime;
        boolean missingDuration = slots.durationMinutes() == null;
        String hourlyPriceText = formatHourlyPriceVnd(service);

        if (pastExplicitTime) {
            String extraDurationAsk = missingDuration ? " và làm trong mấy tiếng ạ?" : " ạ?";
            return new DraftTurnOutcome(
                    "Dạ " + elderTitle + " chọn giúp " + aiSelf + " một giờ thực hiện trong tương lai" + extraDurationAsk,
                    INTENT_BOOKING_AWAITING);
        }

        if (missingTime && missingDuration) {
            String estimated = formatEstimatedDuration(service, slots.workloadSummary());
            String workloadHint = estimated != null
                    ? " (với khối lượng " + slots.workloadSummary() + ", dự kiến khoảng " + estimated + ")"
                    : "";
            return new DraftTurnOutcome(
                    "Dạ gói dịch vụ " + service.getName() + " 1 tiếng giá " + hourlyPriceText + " ạ"
                            + workloadHint + ". "
                            + setting.getElderHonorific()
                            + " muốn đặt mấy tiếng và vào lúc mấy giờ sáng hay chiều ngày nào ạ?",
                    INTENT_BOOKING_AWAITING);
        }

        if (missingDuration) {
            String estimated = formatEstimatedDuration(service, slots.workloadSummary());
            String workloadHint = estimated != null
                    ? " Với khối lượng " + slots.workloadSummary() + ", dự kiến khoảng " + estimated + "."
                    : "";
            return new DraftTurnOutcome(
                    "Dạ gói dịch vụ " + service.getName() + " 1 tiếng giá " + hourlyPriceText + " ạ."
                            + workloadHint + " "
                            + setting.getElderHonorific()
                            + " muốn đặt mấy tiếng vào lúc "
                            + careRequestParser.formatDisplayTime(slots.requestedTime()) + " ạ?",
                    INTENT_BOOKING_AWAITING);
        }

        int finalDuration = slots.durationMinutes();
        long estimatedPrice = CareBookingServiceImpl.calculatePriceForDuration(service, finalDuration);

        if (missingTime) {
            return new DraftTurnOutcome(
                    "Dạ đặt " + formatDurationText(finalDuration)
                            + " giá là " + formatVnd(estimatedPrice) + " đồng ạ. "
                            + setting.getElderHonorific() + " muốn người tới lúc mấy giờ sáng hay chiều ngày nào ạ?",
                    INTENT_BOOKING_AWAITING);
        }

        String workloadPart = slots.workloadSummary() != null
                ? " (" + slots.workloadSummary() + ")"
                : "";

        if (slots.paymentChoice() == VoiceCareRequestParser.PaymentChoice.UNSPECIFIED) {
            String question = awaitingPaymentChoice
                    ? ("Dạ với lịch " + service.getName()
                            + " lúc " + careRequestParser.formatDisplayTime(slots.requestedTime())
                            + ", giá là " + formatVnd(estimatedPrice) + " đồng, "
                            + elderTitle + " muốn thanh toán ngay qua điện thoại hay thanh toán sau cho người chăm sóc ạ?")
                    : ("Dạ " + aiSelf + " đã chốt lịch " + service.getName()
                            + " lúc " + careRequestParser.formatDisplayTime(slots.requestedTime())
                            + workloadPart + ", đặt " + formatDurationText(finalDuration)
                            + " giá là " + formatVnd(estimatedPrice) + " đồng ạ. "
                            + setting.getElderHonorific()
                            + " muốn thanh toán ngay hay thanh toán sau cho người chăm sóc ạ?");
            return new DraftTurnOutcome(
                    question,
                    INTENT_BOOKING_AWAITING_PAYMENT,
                    CompanionAction.ASK_PAYMENT_METHOD.code());
        }

        Elder elder = elders.findById(session.getElderId()).orElseThrow(ResourceNotFoundException::new);
        FamilyMember family = elder.primaryGuardian();
        Smartwatch watch = session.getSmartwatchId() != null
                ? smartwatches.findById(session.getSmartwatchId()).orElse(null)
                : smartwatches.findByElder_Id(elder.getId()).orElse(null);

        BookingPaymentMethod paymentMethod = slots.paymentChoice() == VoiceCareRequestParser.PaymentChoice.PAY_LATER
                ? BookingPaymentMethod.PAY_LATER
                : BookingPaymentMethod.PAY_NOW;

        ServiceRequest draft = new ServiceRequest();
        draft.setElder(elder);
        draft.setServiceAddress(elder.getHomeAddress());
        draft.setSmartwatch(watch);
        draft.setFamilyMember(family);
        draft.setCatalogService(service);
        draft.setServiceName(service.getName());
        draft.setElderVoiceTranscript(buildDraftTranscriptNote(slots, finalDuration, estimatedPrice));
        draft.setRequestedTime(slots.requestedTime());
        draft.setScheduledEnd(slots.requestedTime().plusMinutes(finalDuration));
        draft.setBookedPriceVnd(estimatedPrice);
        draft.setPaymentMethod(paymentMethod);

        if (paymentMethod == BookingPaymentMethod.PAY_LATER) {
            boolean readyForImmediateMatching = tryConfirmPayLaterFromWatch(draft, elder, now);
            ServiceRequest saved = serviceRequests.save(draft);
            if (readyForImmediateMatching && saved != null && saved.getId() != null) {
                saveBookingPointIfAvailable(saved.getId(), saved.getServiceAddress(), resolveElderLocationPoint(elder, saved.getServiceAddress()));
                if (events != null) {
                    events.publishEvent(new CareBookingService.ReadyForMatching(saved.getId()));
                }
                recordPayLaterWatchNotification(saved, family, elder, now);
            }
            return new DraftTurnOutcome(
                    "Dạ " + aiSelf + " đã lên lịch " + draft.getServiceName()
                            + " lúc " + careRequestParser.formatDisplayTime(draft.getRequestedTime())
                            + workloadPart + ", đặt " + formatDurationText(finalDuration)
                            + " giá là " + formatVnd(estimatedPrice) + " đồng"
                            + ", hình thức thanh toán sau trực tiếp cho người chăm sóc"
                            + ". Đã lên lịch thành công, " + elderTitle
                            + " hãy chờ bên " + aiSelf + " báo lại khi có người nhận lịch ạ.",
                    CompanionIntent.DAT_DICH_VU.code());
        }

        draft.setStatus(ServiceRequestStatus.DRAFT_WAITING_FAMILY);
        serviceRequests.save(draft);

        return new DraftTurnOutcome(
                "Dạ " + aiSelf + " đã lên lịch " + draft.getServiceName()
                        + " lúc " + careRequestParser.formatDisplayTime(draft.getRequestedTime())
                        + workloadPart + ", đặt " + formatDurationText(finalDuration)
                        + " giá là " + formatVnd(estimatedPrice) + " đồng"
                        + ", thanh toán ngay trên điện thoại"
                        + ". Đã lên lịch thành công, " + elderTitle
                        + " hãy chờ bên " + aiSelf + " báo lại khi có người nhận lịch ạ.",
                CompanionIntent.DAT_DICH_VU.code());
    }

    private boolean tryConfirmPayLaterFromWatch(ServiceRequest draft, Elder elder, LocalDateTime now) {
        Manager manager = resolveManagerForWatch(elder);
        LocationPoint point = resolveElderLocationPoint(elder, draft.getServiceAddress());
        if (manager == null || point == null || draft.getRequestedTime() == null
                || !draft.getRequestedTime().isAfter(now.plusHours(1))) {
            draft.setStatus(ServiceRequestStatus.DRAFT_WAITING_FAMILY);
            return false;
        }
        draft.setManager(manager);
        draft.setStatus(ServiceRequestStatus.FAMILY_APPROVED);
        draft.setFamilyDecidedAt(now.withNano(0));
        draft.setBookingConfirmedAt(now.withNano(0));
        draft.setMatchingState(ServiceRequest.MatchingState.NOT_STARTED);
        return true;
    }

    private Manager resolveManagerForWatch(Elder elder) {
        if (elder == null) {
            return null;
        }
        if (elder.getManagedByManager() != null) {
            return elder.getManagedByManager();
        }
        if (managers == null) {
            return null;
        }
        Manager manager = managers.findFirstByAccountStatusOrderByCreatedAtAscIdAsc(AccountStatus.ACTIVE).orElse(null);
        if (manager != null) {
            elder.setManagedByManager(manager);
        }
        return manager;
    }

    private LocationPoint resolveElderLocationPoint(Elder elder, String address) {
        if (elder == null || address == null || address.isBlank()) {
            return null;
        }
        if (careLocations != null) {
            LocationPoint homePoint = careLocations.read(CareLocationStore.HOME, elder.getId(), address);
            if (homePoint != null && homePoint.valid()) {
                return homePoint;
            }
        }
        if (jdbc != null) {
            try {
                List<LocationPoint> found = jdbc.query("""
                        SELECT CAST(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.latitude')) AS DOUBLE) AS lat,
                               CAST(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.longitude')) AS DOUBLE) AS lon
                        FROM system_configs
                        WHERE config_group = 'MATCHING_LOCATION' AND config_key = ?
                        """, (rs, rowNum) -> new LocationPoint(rs.getDouble("lat"), rs.getDouble("lon")), address.strip());
                if (!found.isEmpty() && found.getFirst().valid()) {
                    return found.getFirst();
                }
            } catch (DataAccessException ignored) {
                // Fallback to DRAFT_WAITING_FAMILY if system_configs lookup fails
            }
        }
        return null;
    }

    private void saveBookingPointIfAvailable(String requestId, String address, LocationPoint point) {
        if (careLocations == null || requestId == null || address == null || address.isBlank()
                || point == null || !point.valid()) {
            return;
        }
        careLocations.save(CareLocationStore.BOOKING, requestId, address, point);
    }

    private void recordPayLaterWatchNotification(
            ServiceRequest request, FamilyMember family, Elder elder, LocalDateTime time) {
        if (jdbc == null || family == null) {
            return;
        }
        String elderName = elder != null && elder.getFullName() != null ? elder.getFullName() : "người cao tuổi";
        String title = "Lịch đặt từ Đồng hồ AI (Thanh toán sau cho Caregiver)";
        String body = elderName + " đã đặt dịch vụ " + request.getServiceName()
                + " lúc " + careRequestParser.formatDisplayTime(request.getRequestedTime())
                + " với giá " + formatVnd(request.getBookedPriceVnd() != null ? request.getBookedPriceVnd() : 0L)
                + "đ, thanh toán trực tiếp cho người chăm sóc.";
        try {
            jdbc.update("""
                    INSERT INTO user_notifications (
                        id, family_member_id, elder_id, category, title, body,
                        reference_code, amount_vnd, is_read, created_at
                    ) VALUES (?, ?, ?, 'CARE_BOOKING_PAY_LATER', ?, ?, ?, ?, FALSE, ?)
                    """,
                    UUID.randomUUID().toString(),
                    family.getId(),
                    elder != null ? elder.getId() : null,
                    title,
                    body,
                    request.getId(),
                    request.getBookedPriceVnd() != null ? request.getBookedPriceVnd() : 0L,
                    Timestamp.valueOf(time));
        } catch (DataAccessException ignored) {
            // Do not fail booking creation if notification log cannot be written
        }
    }

    private DraftTurnOutcome handleDraftRevision(
            ServiceRequest draft,
            VoiceCareRequestParser.ParsedDraftCommand cmd,
            VoiceCareRequestParser.PaymentChoice paymentChoice,
            AiCompanionSetting setting,
            String elderText,
            LocalDateTime now,
            String aiSelf,
            String elderTitle) {
        if (cmd.hasExplicitTime() && !cmd.requestedTime().isAfter(now)) {
            return new DraftTurnOutcome(
                    "Dạ " + elderTitle + " chọn giúp " + aiSelf + " một giờ thực hiện trong tương lai nhé.",
                    CompanionIntent.DAT_DICH_VU.code());
        }
        CatalogService service = draft.getCatalogService() != null
                ? draft.getCatalogService()
                : catalog.resolveRequestService(draft.getServiceName()).orElse(null);

        if (cmd.hasExplicitService()) {
            var resolved = catalog.resolveRequestService(cmd.serviceName()).orElse(null);
            if (resolved == null || resolved.getPriceVnd() <= 0) {
                return new DraftTurnOutcome(
                        "Dạ dịch vụ này chưa có trong danh mục đặt lịch. " + elderTitle
                                + " có thể nói tên dịch vụ khác ạ.",
                        CompanionIntent.DAT_DICH_VU.code());
            }
            service = resolved;
            draft.setCatalogService(service);
            draft.setServiceName(service.getName());
        }

        Integer existingDuration = null;
        if (draft.getScheduledEnd() != null && draft.getRequestedTime() != null) {
            long mins = Duration.between(draft.getRequestedTime(), draft.getScheduledEnd()).toMinutes();
            if (mins >= 15 && mins <= 1440) {
                existingDuration = (int) mins;
            }
        }

        if (cmd.hasExplicitTime()) {
            draft.setRequestedTime(cmd.requestedTime());
        }

        Integer updatedDuration = existingDuration;
        if (cmd.hasExplicitDuration()) {
            updatedDuration = cmd.durationMinutes();
        } else if (cmd.hasWorkload() && service != null) {
            updatedDuration = careRequestParser.estimateDurationMinutes(
                    service.getName(), cmd.workloadSummary(), service.getDurationMinutes());
        } else if (updatedDuration == null && service != null) {
            updatedDuration = service.getDurationMinutes();
        }

        if (updatedDuration != null && draft.getRequestedTime() != null) {
            draft.setScheduledEnd(draft.getRequestedTime().plusMinutes(updatedDuration));
            if (service != null && service.getPriceVnd() > 0) {
                draft.setBookedPriceVnd(CareBookingServiceImpl.calculatePriceForDuration(service, updatedDuration));
            }
        }

        if (paymentChoice == VoiceCareRequestParser.PaymentChoice.PAY_LATER) {
            draft.setPaymentMethod(BookingPaymentMethod.PAY_LATER);
        } else if (paymentChoice == VoiceCareRequestParser.PaymentChoice.PAY_NOW) {
            draft.setPaymentMethod(BookingPaymentMethod.PAY_NOW);
        }

        String prevTranscript = draft.getElderVoiceTranscript() == null ? "" : draft.getElderVoiceTranscript();
        draft.setElderVoiceTranscript(prevTranscript.isBlank() ? elderText : prevTranscript + " | Sửa: " + elderText);
        serviceRequests.save(draft);

        String durationAndPrice = updatedDuration != null && draft.getBookedPriceVnd() != null
                ? ", đặt " + formatDurationText(updatedDuration)
                        + " giá là " + formatVnd(draft.getBookedPriceVnd()) + " đồng"
                : "";
        String paymentSuffix = draft.getPaymentMethod() == BookingPaymentMethod.PAY_LATER
                ? ", thanh toán sau cho người chăm sóc"
                : ", thanh toán ngay trên điện thoại";
        return new DraftTurnOutcome(
                "Dạ " + aiSelf + " đã sửa lịch thành " + draft.getServiceName()
                        + " lúc " + careRequestParser.formatDisplayTime(draft.getRequestedTime())
                        + durationAndPrice + paymentSuffix + ". Đã lên lịch thành công, "
                        + elderTitle + " hãy chờ bên " + aiSelf + " báo lại khi có người nhận lịch ạ.",
                CompanionIntent.DAT_DICH_VU.code());
    }

    private String formatEstimatedDuration(CatalogService service, String workloadSummary) {
        if (workloadSummary == null || workloadSummary.isBlank()) {
            return null;
        }
        int estimatedMinutes = careRequestParser.estimateDurationMinutes(
                service.getName(), workloadSummary, service.getDurationMinutes());
        return formatDurationText(estimatedMinutes);
    }

    private static String formatHourlyPriceVnd(CatalogService service) {
        long hourlyPrice = CareBookingServiceImpl.calculatePriceForDuration(service, 60);
        return formatVnd(hourlyPrice) + " đồng";
    }

    private static String formatDurationText(int minutes) {
        if (minutes % 60 == 0) {
            return (minutes / 60) + " tiếng";
        }
        if (minutes > 60 && minutes % 60 == 30) {
            return (minutes / 60) + " tiếng rưỡi";
        }
        return minutes + " phút";
    }

    private static String formatVnd(long amount) {
        NumberFormat nf = NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN"));
        return nf.format(amount);
    }

    private static String buildDraftTranscriptNote(
            MergedBookingSlots slots, int durationMinutes, long estimatedPrice) {
        StringBuilder sb = new StringBuilder(slots.combinedTranscript());
        if (slots.workloadSummary() != null && !slots.workloadSummary().isBlank()) {
            sb.append(" | Khối lượng: ").append(slots.workloadSummary());
        }
        sb.append(" | Thời lượng: ").append(formatDurationText(durationMinutes));
        sb.append(" | Dự kiến: ").append(formatVnd(estimatedPrice)).append(" đ");
        return sb.toString();
    }

    private String createEmergencyAlert(String elderId, String smartwatchId, String description) {
        Elder elder = elders.findById(elderId).orElseThrow(ResourceNotFoundException::new);
        Smartwatch watch = smartwatchId != null
                ? smartwatches.findById(smartwatchId).orElse(null)
                : smartwatches.findByElder_Id(elderId).orElse(null);

        EmergencyAlert alert = new EmergencyAlert();
        alert.setElder(elder);
        alert.setSmartwatch(watch);
        alert.setTriggerSource(AlertTriggerSource.WATCH_SOS);
        alert.setSeverity(AlertSeverity.CRITICAL);
        alert.setWatchVoiceAsked(true);
        alert.setElderRespondedOnWatch(true);
        alert.setAlertStatus(AlertStatus.NEW);
        alert.setOccurrenceCount(1);
        alert.setLastTriggeredAt(LocalDateTime.now());
        alert.setDescription(description);
        if (monitoringShiftService != null) {
            monitoringShiftService.findResponsibleStaffForElder(elderId)
                    .or(() -> Optional.ofNullable(elder.getAssignedStaff()))
                    .ifPresent(alert::setAssignedStaff);
        }
        EmergencyAlert saved = emergencyAlerts.save(alert);
        if (alertStreamService != null) {
            var assigned = saved.getAssignedStaff();
            alertStreamService.broadcast("alert.created", new com.carenest.backend.dto.response.EmergencyAlertResponse(
                    saved.getId(),
                    elder.getId(),
                    saved.getTriggerSource(),
                    saved.getAlertStatus(),
                    saved.getCreatedAt(),
                    saved.getSeverity(),
                    assigned == null ? null : assigned.getId(),
                    assigned == null ? null : assigned.getFullName(),
                    null,
                    null,
                    saved.getOccurrenceCount(),
                    saved.getLastTriggeredAt(),
                    saved.getIsSimulated(),
                    saved.getDescription(),
                    elder.getFullName(),
                    false,
                    null));
        }
        return saved.getId();
    }

    static VoiceProfileResponse toVoiceResponse(AiVoiceProfile entity) {
        return new VoiceProfileResponse(
                entity.getId(),
                entity.getCode(),
                entity.getDisplayName(),
                entity.getLanguageCode(),
                entity.getRegion(),
                entity.getGender(),
                entity.getProviderVoiceId(),
                entity.getDefaultSpeechRate(),
                entity.getIsActive());
    }

    static PromptTemplateResponse toTemplateResponse(AiPromptTemplate entity) {
        return new PromptTemplateResponse(
                entity.getId(),
                entity.getCode(),
                entity.getName(),
                entity.getStyleCategory(),
                entity.getSystemPrompt(),
                entity.getSafetyGuardrails(),
                entity.getSampleGreeting(),
                entity.getModelName(),
                entity.getTemperature(),
                entity.getCurrentVersion(),
                entity.getStatus(),
                entity.getIsDefault(),
                entity.getUpdatedAt());
    }

    private static CompanionSettingResponse toSettingResponse(AiCompanionSetting entity) {
        return new CompanionSettingResponse(
                entity.getId(),
                entity.getElderId(),
                entity.getPromptTemplateId(),
                entity.getVoiceProfileId(),
                entity.getCompanionName(),
                entity.getElderHonorific(),
                entity.getAiSelfPronoun(),
                entity.getSpeechRate(),
                entity.getVolumeLevel(),
                entity.getMicSensitivity(),
                entity.getWakeWordEnabled(),
                entity.getQuietHoursStart(),
                entity.getQuietHoursEnd(),
                entity.getCustomFamilyInstructions(),
                entity.getAutoEscalateDistress(),
                entity.getConfigVersion(),
                entity.getUpdatedAt());
    }

    private static CompanionSessionResponse toSessionResponse(AiCompanionSession entity) {
        return new CompanionSessionResponse(
                entity.getId(),
                entity.getElderId(),
                entity.getSmartwatchId(),
                entity.getTriggerType(),
                entity.getAppliedTemplateId(),
                entity.getAppliedConfigVersion(),
                entity.getStatus(),
                entity.getTurnCount(),
                entity.getSafetyEscalated(),
                entity.getEmergencyAlertId(),
                entity.getStartedAt(),
                entity.getEndedAt());
    }
}
