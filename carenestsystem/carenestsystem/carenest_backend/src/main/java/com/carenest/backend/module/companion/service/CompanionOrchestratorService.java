package com.carenest.backend.module.companion.service;

import com.carenest.backend.integration.gemini.GeminiClient;
import com.carenest.backend.integration.googlecloud.GoogleCloudSpeechClient;
import com.carenest.backend.module.companion.entity.*;
import com.carenest.backend.module.companion.repository.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class CompanionOrchestratorService {

    private static final List<String> CRITICAL_KEYWORDS = List.of(
            "đau ngực", "khó thở", "ngã rồi", "té rồi", "chóng mặt quá", "choáng", "cứu tôi", "cấp cứu"
    );

    private final AiCompanionSettingRepository settingRepo;
    private final AiPromptTemplateRepository templateRepo;
    private final AiVoiceProfileRepository voiceRepo;
    private final AiCompanionSessionRepository sessionRepo;
    private final AiConversationTurnRepository turnRepo;
    private final GeminiClient geminiClient;
    private final GoogleCloudSpeechClient googleSpeechClient;
    private final JdbcTemplate jdbcTemplate;

    public CompanionOrchestratorService(
            AiCompanionSettingRepository settingRepo,
            AiPromptTemplateRepository templateRepo,
            AiVoiceProfileRepository voiceRepo,
            AiCompanionSessionRepository sessionRepo,
            AiConversationTurnRepository turnRepo,
            GeminiClient geminiClient,
            GoogleCloudSpeechClient googleSpeechClient,
            JdbcTemplate jdbcTemplate
    ) {
        this.settingRepo = settingRepo;
        this.templateRepo = templateRepo;
        this.voiceRepo = voiceRepo;
        this.sessionRepo = sessionRepo;
        this.turnRepo = turnRepo;
        this.geminiClient = geminiClient;
        this.googleSpeechClient = googleSpeechClient;
        this.jdbcTemplate = jdbcTemplate;
    }

    public AiCompanionSetting getOrCreateDefaultSetting(String elderId) {
        return settingRepo.findByElderId(elderId).orElseGet(() -> {
            AiPromptTemplate defaultTpl = templateRepo.findFirstByIsDefaultTrueAndStatus("PUBLISHED")
                    .orElseThrow(() -> new IllegalArgumentException("Chưa có prompt template mặc định"));
            AiVoiceProfile defaultVoice = voiceRepo.findByIsActiveTrue().stream().findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Chưa có voice profile hoạt động"));

            AiCompanionSetting s = new AiCompanionSetting();
            s.setElderId(elderId);
            s.setPromptTemplateId(defaultTpl.getId());
            s.setVoiceProfileId(defaultVoice.getId());
            return settingRepo.save(s);
        });
    }

    @Transactional
    public AiCompanionSession startSession(String elderId, String smartwatchId, String triggerType) {
        AiCompanionSetting setting = getOrCreateDefaultSetting(elderId);
        AiCompanionSession session = new AiCompanionSession();
        session.setElderId(elderId);
        session.setSmartwatchId(smartwatchId);
        session.setTriggerType(triggerType != null ? triggerType : "MANUAL_PTT");
        session.setAppliedTemplateId(setting.getPromptTemplateId());
        session.setAppliedConfigVersion(setting.getConfigVersion());
        return sessionRepo.save(session);
    }

    @Transactional
    public Map<String, Object> processVoiceTurn(String sessionId, byte[] audioBytes, String textOverride) {
        long start = System.currentTimeMillis();
        AiCompanionSession session = sessionRepo.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy phiên hội thoại: " + sessionId));

        AiCompanionSetting setting = getOrCreateDefaultSetting(session.getElderId());
        AiVoiceProfile voice = voiceRepo.findById(setting.getVoiceProfileId()).orElseThrow();
        AiPromptTemplate template = templateRepo.findById(setting.getPromptTemplateId()).orElseThrow();

        String elderText = (textOverride != null && !textOverride.isBlank())
                ? textOverride
                : googleSpeechClient.speechToText(audioBytes, voice.getLanguageCode());

        if (elderText.isBlank()) {
            String retryMsg = "Dạ, " + setting.getAiSelfPronoun().toLowerCase() + " chưa nghe rõ lắm, "
                    + setting.getElderHonorific().toLowerCase() + " nói lại giúp với nhé.";
            String retryAudio = googleSpeechClient.textToSpeechBase64(
                    retryMsg, voice.getProviderVoiceId(), setting.getSpeechRate().doubleValue());
            return Map.of("transcript", "", "replyText", retryMsg, "audioBase64", retryAudio, "safetyEscalated", false);
        }

        int nextIdx = session.getTurnCount() + 1;
        boolean isCritical = isCriticalDistress(elderText);

        AiConversationTurn elderTurn = new AiConversationTurn();
        elderTurn.setSessionId(sessionId);
        elderTurn.setTurnIndex(nextIdx);
        elderTurn.setSpeaker("ELDERLY");
        elderTurn.setTranscriptText(elderText);
        elderTurn.setSafetyFlag(isCritical ? "CRITICAL_SOS" : "NONE");
        turnRepo.save(elderTurn);

        String replyText;
        String alertId = null;

        if (isCritical && Boolean.TRUE.equals(setting.getAutoEscalateDistress())) {
            replyText = setting.getElderHonorific() + " ơi bình tĩnh ngồi yên tại chỗ nhé! "
                    + setting.getAiSelfPronoun() + " đã gửi cảnh báo khẩn cấp cho người thân và đội trực CareNest ngay bây giờ rồi ạ.";
            alertId = createEmergencyAlert(session.getElderId(), session.getSmartwatchId());
            session.setSafetyEscalated(true);
            session.setEmergencyAlertId(alertId);
            session.setStatus("ESCALATED");
        } else {
            String assembledPrompt = assemblePrompt(template, setting, session.getElderId());
            replyText = geminiClient.generateReply(assembledPrompt, elderText, template.getModelName());
        }

        String audioBase64 = googleSpeechClient.textToSpeechBase64(
                replyText, voice.getProviderVoiceId(), setting.getSpeechRate().doubleValue());
        int latency = (int) (System.currentTimeMillis() - start);

        AiConversationTurn aiTurn = new AiConversationTurn();
        aiTurn.setSessionId(sessionId);
        aiTurn.setTurnIndex(nextIdx + 1);
        aiTurn.setSpeaker("ASSISTANT");
        aiTurn.setTranscriptText(replyText);
        aiTurn.setTotalLatencyMs(latency);
        turnRepo.save(aiTurn);

        session.setTurnCount(nextIdx + 1);
        sessionRepo.save(session);

        syncSmartwatchConversationNote(session.getElderId(), elderText, replyText);

        return Map.of(
                "transcript", elderText,
                "replyText", replyText,
                "audioBase64", audioBase64,
                "safetyEscalated", isCritical,
                "emergencyAlertId", alertId != null ? alertId : "",
                "latencyMs", latency
        );
    }

    @Transactional
    public AiCompanionSession endSession(String sessionId) {
        AiCompanionSession session = sessionRepo.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy phiên hội thoại: " + sessionId));
        if ("ACTIVE".equals(session.getStatus())) {
            session.setStatus("COMPLETED");
        }
        session.setEndedAt(LocalDateTime.now());
        return sessionRepo.save(session);
    }

    private boolean isCriticalDistress(String text) {
        String lower = text.toLowerCase();
        return CRITICAL_KEYWORDS.stream().anyMatch(lower::contains);
    }

    private String assemblePrompt(AiPromptTemplate template, AiCompanionSetting setting, String elderId) {
        String healthSnapshot = "Chưa có dữ liệu đo mới";
        String smartwatchContext = "";
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT heart_rate, spo2 FROM vital_records WHERE elder_id = ? ORDER BY measured_at DESC LIMIT 1",
                    elderId
            );
            if (!rows.isEmpty()) {
                Map<String, Object> r = rows.get(0);
                healthSnapshot = "Nhịp tim " + r.get("heart_rate") + " bpm, SpO2 " + r.get("spo2") + "%";
            }
            List<Map<String, Object>> watchRows = jdbcTemplate.queryForList(
                    "SELECT companion_role_title, companion_questions FROM smartwatches WHERE elder_id = ? LIMIT 1",
                    elderId
            );
            if (!watchRows.isEmpty()) {
                Map<String, Object> w = watchRows.get(0);
                smartwatchContext = "\n[Cấu hình đồng hồ] Vai trò: " + w.get("companion_role_title")
                        + ", Câu hỏi gợi ý: " + w.get("companion_questions");
            }
        } catch (Exception ignored) {
        }

        String prompt = template.getSystemPrompt()
                .replace("{{companion_name}}", setting.getCompanionName())
                .replace("{{ai_self_pronoun}}", setting.getAiSelfPronoun())
                .replace("{{elder_honorific}}", setting.getElderHonorific())
                .replace("{{elder_name}}", setting.getElderHonorific())
                .replace("{{family_instructions}}", setting.getCustomFamilyInstructions() != null ? setting.getCustomFamilyInstructions() : "")
                .replace("{{health_snapshot}}", healthSnapshot);

        return prompt + smartwatchContext + "\n\n[SAFETY GUARDRAILS]\n" + template.getSafetyGuardrails();
    }

    public void syncSmartwatchRoleTitle(String elderId, String roleTitle) {
        try {
            jdbcTemplate.update(
                    "UPDATE smartwatches SET companion_role_title = ?, last_sync_at = NOW() WHERE elder_id = ?",
                    roleTitle, elderId
            );
        } catch (Exception ignored) {
        }
    }

    private void syncSmartwatchConversationNote(String elderId, String elderText, String replyText) {
        try {
            String note = "Elder: " + elderText + " | AI: " + replyText;
            jdbcTemplate.update(
                    "UPDATE smartwatches SET last_conversation_note = ?, last_sync_at = NOW() WHERE elder_id = ?",
                    note, elderId
            );
        } catch (Exception ignored) {
        }
    }

    private String createEmergencyAlert(String elderId, String smartwatchId) {
        String alertId = UUID.randomUUID().toString();
        jdbcTemplate.update(
                "INSERT INTO emergency_alerts (id, elder_id, smartwatch_id, trigger_source, watch_voice_asked, elder_responded_on_watch, alert_status) " +
                "VALUES (?, ?, ?, 'WATCH_SOS', TRUE, TRUE, 'NEW')",
                alertId, elderId, smartwatchId
        );
        return alertId;
    }
}
