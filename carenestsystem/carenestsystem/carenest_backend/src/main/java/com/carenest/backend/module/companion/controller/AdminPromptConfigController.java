package com.carenest.backend.module.companion.controller;

import com.carenest.backend.common.ApiResponse;
import com.carenest.backend.module.companion.entity.AiPromptTemplate;
import com.carenest.backend.module.companion.entity.AiVoiceProfile;
import com.carenest.backend.module.companion.repository.AiPromptTemplateRepository;
import com.carenest.backend.module.companion.repository.AiVoiceProfileRepository;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/ai")
public class AdminPromptConfigController {

    private final AiPromptTemplateRepository templateRepo;
    private final AiVoiceProfileRepository voiceRepo;

    public AdminPromptConfigController(AiPromptTemplateRepository templateRepo, AiVoiceProfileRepository voiceRepo) {
        this.templateRepo = templateRepo;
        this.voiceRepo = voiceRepo;
    }

    @GetMapping("/voices")
    public ApiResponse<List<AiVoiceProfile>> listVoices() {
        return ApiResponse.ok(voiceRepo.findAll());
    }

    @GetMapping("/prompts")
    public ApiResponse<List<AiPromptTemplate>> listPrompts() {
        return ApiResponse.ok(templateRepo.findAll());
    }

    @PostMapping("/prompts")
    public ApiResponse<AiPromptTemplate> createPrompt(@RequestBody AiPromptTemplate req) {
        req.setUpdatedAt(LocalDateTime.now());
        return ApiResponse.ok("Tạo prompt template thành công", templateRepo.save(req));
    }

    @PutMapping("/prompts/{id}")
    public ApiResponse<AiPromptTemplate> updatePrompt(@PathVariable String id, @RequestBody AiPromptTemplate req) {
        AiPromptTemplate existing = templateRepo.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy template: " + id));
        existing.setName(req.getName());
        existing.setSystemPrompt(req.getSystemPrompt());
        existing.setSafetyGuardrails(req.getSafetyGuardrails());
        existing.setSampleGreeting(req.getSampleGreeting());
        existing.setCurrentVersion(existing.getCurrentVersion() + 1);
        existing.setUpdatedAt(LocalDateTime.now());
        return ApiResponse.ok("Cập nhật prompt template thành công", templateRepo.save(existing));
    }
}
