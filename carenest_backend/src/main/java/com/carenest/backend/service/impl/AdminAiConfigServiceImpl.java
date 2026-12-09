package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.AdminPromptTemplateRequest;
import com.carenest.backend.dto.response.PromptTemplateResponse;
import com.carenest.backend.dto.response.VoiceProfileResponse;
import com.carenest.backend.entity.AiPromptTemplate;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.AiPromptTemplateRepository;
import com.carenest.backend.repository.AiVoiceProfileRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.AdminAiConfigService;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminAiConfigServiceImpl implements AdminAiConfigService {
    private final AiPromptTemplateRepository templates;
    private final AiVoiceProfileRepository voices;

    @Override
    public List<VoiceProfileResponse> listVoices(CustomUserDetails actor) {
        requireAdmin(actor);
        return voices.findAll().stream()
                .map(CompanionServiceImpl::toVoiceResponse)
                .toList();
    }

    @Override
    public List<PromptTemplateResponse> listPrompts(CustomUserDetails actor) {
        requireAdmin(actor);
        return templates.findAll().stream()
                .map(CompanionServiceImpl::toTemplateResponse)
                .toList();
    }

    @Override
    @Transactional
    public PromptTemplateResponse createPrompt(CustomUserDetails actor, AdminPromptTemplateRequest request) {
        requireAdmin(actor);
        if (request.code() == null || request.code().isBlank()) {
            throw new BadRequestException();
        }
        var entity = new AiPromptTemplate();
        entity.setCode(request.code().trim());
        entity.setName(request.name().trim());
        if (request.styleCategory() != null && !request.styleCategory().isBlank()) {
            entity.setStyleCategory(request.styleCategory().trim());
        }
        entity.setSystemPrompt(request.systemPrompt());
        entity.setSafetyGuardrails(request.safetyGuardrails());
        entity.setSampleGreeting(request.sampleGreeting());
        if (request.modelName() != null && !request.modelName().isBlank()) {
            entity.setModelName(request.modelName().trim());
        }
        if (request.temperature() != null) {
            entity.setTemperature(request.temperature());
        }
        entity.setUpdatedByAdminId(actor.id());
        entity.setUpdatedAt(LocalDateTime.now());
        return CompanionServiceImpl.toTemplateResponse(templates.save(entity));
    }

    @Override
    @Transactional
    public PromptTemplateResponse updatePrompt(CustomUserDetails actor, String id, AdminPromptTemplateRequest request) {
        requireAdmin(actor);
        AiPromptTemplate existing = templates.findById(id)
                .orElseThrow(ResourceNotFoundException::new);
        existing.setName(request.name().trim());
        if (request.styleCategory() != null && !request.styleCategory().isBlank()) {
            existing.setStyleCategory(request.styleCategory().trim());
        }
        existing.setSystemPrompt(request.systemPrompt());
        existing.setSafetyGuardrails(request.safetyGuardrails());
        existing.setSampleGreeting(request.sampleGreeting());
        if (request.modelName() != null && !request.modelName().isBlank()) {
            existing.setModelName(request.modelName().trim());
        }
        if (request.temperature() != null) {
            existing.setTemperature(request.temperature());
        }
        existing.setCurrentVersion(existing.getCurrentVersion() + 1);
        existing.setUpdatedByAdminId(actor.id());
        existing.setUpdatedAt(LocalDateTime.now());
        return CompanionServiceImpl.toTemplateResponse(templates.save(existing));
    }

    private static void requireAdmin(CustomUserDetails actor) {
        if (actor.role() != UserRole.ADMIN) {
            throw new ForbiddenException();
        }
    }
}
