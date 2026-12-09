package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.ReorderTemplateRequest;
import com.carenest.backend.dto.request.VerificationTemplateRequest;
import com.carenest.backend.dto.response.VerificationTemplateResponse;
import com.carenest.backend.entity.VerificationQuestionTemplate;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.ManagerRepository;
import com.carenest.backend.repository.VerificationQuestionTemplateRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.VerificationTemplateService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VerificationTemplateServiceImpl implements VerificationTemplateService {
    private final VerificationQuestionTemplateRepository repository;
    private final ManagerRepository managers;
    private final ObjectMapper mapper;

    /** Lấy danh sách mẫu câu hỏi xác minh theo nguồn cảnh báo và trạng thái kích hoạt, sắp theo sortOrder tăng dần. */
    @Override
    public List<VerificationTemplateResponse> list(AlertTriggerSource triggerSource, Boolean activeOnly) {
        List<VerificationQuestionTemplate> rows;
        boolean onlyActive = Boolean.TRUE.equals(activeOnly);
        if (triggerSource != null && onlyActive) {
            rows = repository.findByTriggerSourceAndIsActiveTrueOrderBySortOrderAscCreatedAtAsc(triggerSource);
        } else if (triggerSource != null) {
            rows = repository.findByTriggerSourceOrderBySortOrderAscCreatedAtAsc(triggerSource);
        } else if (onlyActive) {
            rows = repository.findByIsActiveTrueOrderByTriggerSourceAscSortOrderAscCreatedAtAsc();
        } else {
            rows = repository.findAllByOrderByTriggerSourceAscSortOrderAscCreatedAtAsc();
        }
        return rows.stream().map(this::toResponse).toList();
    }

    /** Tạo mới một bộ mẫu câu hỏi xác minh theo loại tình huống (tự tăng sortOrder nếu bỏ trống). */
    @Override
    @Transactional
    public VerificationTemplateResponse create(CustomUserDetails actor, VerificationTemplateRequest request) {
        List<String> cleanQuestions = sanitizeQuestions(request.questions());
        int nextOrder = request.sortOrder() != null
                ? request.sortOrder()
                : repository.findByTriggerSourceOrderBySortOrderAscCreatedAtAsc(request.triggerSource()).size() + 1;

        VerificationQuestionTemplate entity = new VerificationQuestionTemplate();
        entity.setTriggerSource(request.triggerSource());
        entity.setTitle(request.title().trim());
        entity.setQuestionsJson(mapper.valueToTree(cleanQuestions));
        entity.setSortOrder(nextOrder);
        entity.setIsActive(request.isActive() == null || request.isActive());
        entity.setUpdatedAt(LocalDateTime.now());
        if (actor != null && actor.role() == UserRole.MANAGER) {
            managers.findById(actor.id()).ifPresent(entity::setCreatedByManager);
        }
        return toResponse(repository.save(entity));
    }

    /** Cập nhật nội dung, loại sự cố, danh sách câu hỏi và thứ tự của một bộ mẫu. */
    @Override
    @Transactional
    public VerificationTemplateResponse update(String id, VerificationTemplateRequest request) {
        VerificationQuestionTemplate entity = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
        List<String> cleanQuestions = sanitizeQuestions(request.questions());

        entity.setTriggerSource(request.triggerSource());
        entity.setTitle(request.title().trim());
        entity.setQuestionsJson(mapper.valueToTree(cleanQuestions));
        if (request.sortOrder() != null) {
            entity.setSortOrder(request.sortOrder());
        }
        if (request.isActive() != null) {
            entity.setIsActive(request.isActive());
        }
        entity.setUpdatedAt(LocalDateTime.now());
        return toResponse(repository.save(entity));
    }

    /** Sắp xếp lại thứ tự hiển thị (UP / DOWN hoặc sortOrder cụ thể) trong cùng nhóm tình huống. */
    @Override
    @Transactional
    public VerificationTemplateResponse reorder(String id, ReorderTemplateRequest request) {
        VerificationQuestionTemplate entity = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
        if (request.sortOrder() != null) {
            entity.setSortOrder(request.sortOrder());
            entity.setUpdatedAt(LocalDateTime.now());
            return toResponse(repository.save(entity));
        }

        String dir = request.direction() == null ? "" : request.direction().trim().toUpperCase();
        if (!dir.equals("UP") && !dir.equals("DOWN")) {
            throw new BadRequestException("direction must be UP or DOWN, or provide sortOrder");
        }

        List<VerificationQuestionTemplate> group =
                repository.findByTriggerSourceOrderBySortOrderAscCreatedAtAsc(entity.getTriggerSource());
        int idx = -1;
        for (int i = 0; i < group.size(); i++) {
            if (group.get(i).getId().equals(id)) {
                idx = i;
                break;
            }
        }
        int swapIdx = dir.equals("UP") ? idx - 1 : idx + 1;
        if (idx >= 0 && swapIdx >= 0 && swapIdx < group.size()) {
            VerificationQuestionTemplate neighbor = group.get(swapIdx);
            int curOrder = entity.getSortOrder();
            int neighborOrder = neighbor.getSortOrder();
            if (curOrder == neighborOrder) {
                neighborOrder = dir.equals("UP") ? Math.max(1, curOrder - 1) : curOrder + 1;
            }
            entity.setSortOrder(neighborOrder);
            neighbor.setSortOrder(curOrder);
            LocalDateTime now = LocalDateTime.now();
            entity.setUpdatedAt(now);
            neighbor.setUpdatedAt(now);
            repository.save(neighbor);
            return toResponse(repository.save(entity));
        }
        return toResponse(entity);
    }

    /** Bật/tắt trạng thái kích hoạt của mẫu câu hỏi xác minh. */
    @Override
    @Transactional
    public VerificationTemplateResponse toggleActive(String id) {
        VerificationQuestionTemplate entity = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
        entity.setIsActive(!Boolean.TRUE.equals(entity.getIsActive()));
        entity.setUpdatedAt(LocalDateTime.now());
        return toResponse(repository.save(entity));
    }

    /** Xóa mẫu câu hỏi xác minh theo UUID. */
    @Override
    @Transactional
    public void delete(String id) {
        VerificationQuestionTemplate entity = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
        repository.delete(entity);
    }

    private List<String> sanitizeQuestions(List<String> raw) {
        List<String> clean = raw == null ? List.of() : raw.stream()
                .filter(q -> q != null && !q.isBlank())
                .map(String::trim)
                .toList();
        if (clean.isEmpty()) {
            throw new BadRequestException("At least one verification question is required");
        }
        return clean;
    }

    private VerificationTemplateResponse toResponse(VerificationQuestionTemplate entity) {
        List<String> questions = new ArrayList<>();
        JsonNode node = entity.getQuestionsJson();
        if (node != null && node.isArray()) {
            node.forEach(item -> {
                if (item != null && !item.asText().isBlank()) {
                    questions.add(item.asText());
                }
            });
        }
        return new VerificationTemplateResponse(
                entity.getId(),
                entity.getTriggerSource(),
                entity.getTitle(),
                questions,
                entity.getSortOrder(),
                entity.getIsActive(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }
}
