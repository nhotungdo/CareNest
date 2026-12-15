package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.ReorderTemplateRequest;
import com.carenest.backend.dto.request.VerificationTemplateRequest;
import com.carenest.backend.dto.response.VerificationTemplateResponse;
import com.carenest.backend.entity.VerificationQuestionTemplate;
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

    /** Lấy danh sách mẫu câu hỏi xác minh theo tình huống cảnh báo và trạng thái kích hoạt, sắp theo sortOrder tăng dần. */
    /** Lấy danh sách mẫu câu hỏi xác minh sắp xếp theo thứ tự ưu tiên (displayOrder tăng dần). */
    @Override
    public List<VerificationTemplateResponse> list(String triggerSource, Boolean activeOnly) {
        String source = triggerSource == null || triggerSource.isBlank() ? null : triggerSource.trim();
        List<VerificationQuestionTemplate> rows;
        boolean onlyActive = Boolean.TRUE.equals(activeOnly);
        if (source != null && onlyActive) {
            rows = repository.findByTriggerSourceAndIsActiveTrueOrderBySortOrderAscCreatedAtAsc(source);
        } else if (source != null) {
            rows = repository.findByTriggerSourceOrderBySortOrderAscCreatedAtAsc(source);
        } else if (onlyActive) {
            rows = repository.findByIsActiveTrueOrderBySortOrderAscCreatedAtAsc();
        } else {
            rows = repository.findAllByOrderBySortOrderAscCreatedAtAsc();
        }
        return rows.stream().map(this::toResponse).toList();
    }

    /** Tạo mới một bộ mẫu câu hỏi xác minh (hỗ trợ Manager nhập tự do tình huống cảnh báo, tự tăng sortOrder toàn cục). */
    /** Tạo mẫu câu hỏi xác minh mới (UC-38) và tự cấp thứ tự ưu tiên cuối danh sách. */
    @Override
    @Transactional
    public VerificationTemplateResponse create(CustomUserDetails actor, VerificationTemplateRequest request) {
        List<String> cleanQuestions = sanitizeQuestions(request.questions());
        int nextOrder = request.sortOrder() != null
                ? request.sortOrder()
                : repository.findAllByOrderBySortOrderAscCreatedAtAsc().size() + 1;

        VerificationQuestionTemplate entity = new VerificationQuestionTemplate();
        entity.setTriggerSource(request.triggerSource().trim());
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

    /** Cập nhật nội dung, tình huống cảnh báo, danh sách câu hỏi và thứ tự của một bộ mẫu. */
    @Override
    @Transactional
    public VerificationTemplateResponse update(String id, VerificationTemplateRequest request) {
        VerificationQuestionTemplate entity = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
        List<String> cleanQuestions = sanitizeQuestions(request.questions());

        entity.setTriggerSource(request.triggerSource().trim());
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

    /** Sắp xếp lại thứ tự hiển thị (kéo-thả tới vị trí sortOrder cụ thể), tự chuẩn hóa 1..N. */
    /** Cập nhật thứ tự ưu tiên khi Manager kéo-thả (reorder) mẫu câu hỏi trong 1 transaction. */
    @Override
    @Transactional
    public VerificationTemplateResponse reorder(String id, ReorderTemplateRequest request) {
        VerificationQuestionTemplate entity = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
        List<VerificationQuestionTemplate> ordered =
                new ArrayList<>(repository.findAllByOrderBySortOrderAscCreatedAtAsc());
        int idx = -1;
        for (int i = 0; i < ordered.size(); i++) {
            if (ordered.get(i).getId().equals(id)) {
                idx = i;
                break;
            }
        }
        if (idx < 0) {
            return toResponse(entity);
        }

        int targetIdx;
        if (request.sortOrder() != null) {
            targetIdx = Math.max(0, Math.min(ordered.size() - 1, request.sortOrder() - 1));
        } else {
            String dir = request.direction() == null ? "" : request.direction().trim().toUpperCase();
            if (!dir.equals("UP") && !dir.equals("DOWN")) {
                throw new BadRequestException("direction must be UP or DOWN, or provide sortOrder");
            }
            targetIdx = dir.equals("UP") ? idx - 1 : idx + 1;
            if (targetIdx < 0 || targetIdx >= ordered.size()) {
                return toResponse(entity);
            }
        }

        VerificationQuestionTemplate current = ordered.remove(idx);
        ordered.add(targetIdx, current);

        LocalDateTime now = LocalDateTime.now();
        for (int i = 0; i < ordered.size(); i++) {
            VerificationQuestionTemplate row = ordered.get(i);
            int targetOrder = i + 1;
            if (!Integer.valueOf(targetOrder).equals(row.getSortOrder())) {
                row.setSortOrder(targetOrder);
                row.setUpdatedAt(now);
                repository.save(row);
            }
        }
        return toResponse(current);
    }

    /** Bật/tắt trạng thái kích hoạt của mẫu câu hỏi xác minh. */
    /** Bật/tắt trạng thái kích hoạt mẫu câu hỏi xác minh. */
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
