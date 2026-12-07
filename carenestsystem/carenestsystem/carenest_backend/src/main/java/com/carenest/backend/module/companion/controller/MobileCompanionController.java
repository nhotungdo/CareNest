package com.carenest.backend.module.companion.controller;

import com.carenest.backend.common.ApiResponse;
import com.carenest.backend.integration.googlecloud.GoogleCloudSpeechClient;
import com.carenest.backend.module.companion.entity.AiCompanionSession;
import com.carenest.backend.module.companion.entity.AiCompanionSetting;
import com.carenest.backend.module.companion.entity.AiVoiceProfile;
import com.carenest.backend.module.companion.repository.*;
import com.carenest.backend.module.companion.service.CompanionOrchestratorService;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/companion/elders/{elderId}")
public class MobileCompanionController {

    private final CompanionOrchestratorService orchestratorService;
    private final AiCompanionSettingRepository settingRepo;
    private final AiPromptTemplateRepository templateRepo;
    private final AiVoiceProfileRepository voiceRepo;
    private final AiCompanionSessionRepository sessionRepo;
    private final GoogleCloudSpeechClient googleSpeechClient;

    public MobileCompanionController(
            CompanionOrchestratorService orchestratorService,
            AiCompanionSettingRepository settingRepo,
            AiPromptTemplateRepository templateRepo,
            AiVoiceProfileRepository voiceRepo,
            AiCompanionSessionRepository sessionRepo,
            GoogleCloudSpeechClient googleSpeechClient
    ) {
        this.orchestratorService = orchestratorService;
        this.settingRepo = settingRepo;
        this.templateRepo = templateRepo;
        this.voiceRepo = voiceRepo;
        this.sessionRepo = sessionRepo;
        this.googleSpeechClient = googleSpeechClient;
    }

    @GetMapping("/options")
    public ApiResponse<Map<String, Object>> getOptions(@PathVariable String elderId) {
        return ApiResponse.ok(Map.of(
                "templates", templateRepo.findByStatus("PUBLISHED"),
                "voices", voiceRepo.findByIsActiveTrue()
        ));
    }

    @GetMapping("/settings")
    public ApiResponse<AiCompanionSetting> getSettings(@PathVariable String elderId) {
        return ApiResponse.ok(orchestratorService.getOrCreateDefaultSetting(elderId));
    }

    @PutMapping("/settings")
    public ApiResponse<AiCompanionSetting> updateSettings(
            @PathVariable String elderId,
            @RequestBody AiCompanionSetting req
    ) {
        AiCompanionSetting existing = orchestratorService.getOrCreateDefaultSetting(elderId);
        existing.setPromptTemplateId(req.getPromptTemplateId());
        existing.setVoiceProfileId(req.getVoiceProfileId());
        existing.setCompanionName(req.getCompanionName());
        existing.setElderHonorific(req.getElderHonorific());
        existing.setAiSelfPronoun(req.getAiSelfPronoun());
        existing.setSpeechRate(req.getSpeechRate());
        existing.setVolumeLevel(req.getVolumeLevel());
        existing.setMicSensitivity(req.getMicSensitivity());
        existing.setWakeWordEnabled(req.getWakeWordEnabled());
        existing.setCustomFamilyInstructions(req.getCustomFamilyInstructions());
        existing.setAutoEscalateDistress(req.getAutoEscalateDistress());
        existing.setConfigVersion(existing.getConfigVersion() + 1);
        existing.setUpdatedAt(LocalDateTime.now());
        AiCompanionSetting saved = settingRepo.save(existing);
        orchestratorService.syncSmartwatchRoleTitle(
                elderId, saved.getAiSelfPronoun() + " (" + saved.getCompanionName() + ")");
        return ApiResponse.ok("Đã lưu cài đặt AI Companion", saved);
    }

    @PostMapping("/settings/preview")
    public ApiResponse<Map<String, String>> previewVoice(@PathVariable String elderId) {
        AiCompanionSetting setting = orchestratorService.getOrCreateDefaultSetting(elderId);
        AiVoiceProfile voice = voiceRepo.findById(setting.getVoiceProfileId()).orElseThrow();
        String greeting = setting.getAiSelfPronoun() + " chào " + setting.getElderHonorific()
                + ", hôm nay " + setting.getElderHonorific() + " thấy trong người thế nào ạ?";
        String audioBase64 = googleSpeechClient.textToSpeechBase64(
                greeting, voice.getProviderVoiceId(), setting.getSpeechRate().doubleValue());
        return ApiResponse.ok(Map.of("greetingText", greeting, "audioBase64", audioBase64));
    }

    @GetMapping("/sessions")
    public ApiResponse<List<AiCompanionSession>> listSessions(@PathVariable String elderId) {
        return ApiResponse.ok(sessionRepo.findByElderIdOrderByStartedAtDesc(elderId));
    }
}
