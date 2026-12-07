package com.carenest.backend.module.companion.controller;

import com.carenest.backend.common.ApiResponse;
import com.carenest.backend.module.companion.entity.AiCompanionSession;
import com.carenest.backend.module.companion.entity.AiCompanionSetting;
import com.carenest.backend.module.companion.service.CompanionOrchestratorService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/watch/companion")
public class WatchCompanionController {

    private final CompanionOrchestratorService orchestratorService;

    public WatchCompanionController(CompanionOrchestratorService orchestratorService) {
        this.orchestratorService = orchestratorService;
    }

    @GetMapping("/bootstrap")
    public ApiResponse<AiCompanionSetting> bootstrap(@RequestParam String elderId) {
        return ApiResponse.ok(orchestratorService.getOrCreateDefaultSetting(elderId));
    }

    @PostMapping("/sessions")
    public ApiResponse<AiCompanionSession> startSession(
            @RequestParam String elderId,
            @RequestParam(required = false) String smartwatchId,
            @RequestParam(defaultValue = "MANUAL_PTT") String triggerType
    ) {
        return ApiResponse.ok("Bắt đầu phiên hội thoại",
                orchestratorService.startSession(elderId, smartwatchId, triggerType));
    }

    @PostMapping(value = "/sessions/{sessionId}/turns/voice", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<Map<String, Object>> sendVoiceTurn(
            @PathVariable String sessionId,
            @RequestPart(value = "audio", required = false) MultipartFile audio,
            @RequestParam(value = "textOverride", required = false) String textOverride
    ) throws IOException {
        byte[] bytes = audio != null ? audio.getBytes() : new byte[0];
        return ApiResponse.ok(orchestratorService.processVoiceTurn(sessionId, bytes, textOverride));
    }

    @PostMapping("/sessions/{sessionId}/end")
    public ApiResponse<AiCompanionSession> endSession(@PathVariable String sessionId) {
        return ApiResponse.ok("Đã kết thúc phiên hội thoại", orchestratorService.endSession(sessionId));
    }
}
