package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.FeedbackResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.Feedback;
import com.carenest.backend.enums.FeedbackCategory;
import com.carenest.backend.enums.FeedbackStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.NotImplementedException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.AdminRepository;
import com.carenest.backend.repository.FeedbackRepository;
import com.carenest.backend.repository.ManagerRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.FeedbackService;
import java.util.EnumSet;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FeedbackServiceImpl implements FeedbackService {
    private final FeedbackRepository repository;
    private final AdminRepository adminRepository;
    private final ManagerRepository managerRepository;

    @Override
    public FeedbackResponse get(CustomUserDetails actor, String id) {
        throw new NotImplementedException();
    }

    @Override
    public PageResponse<FeedbackResponse> list(
            CustomUserDetails actor, FeedbackCategory category, int page, int size) {
        var allowed = allowedCategories(actor.role());
        if (category != null && !allowed.contains(category)) {
            throw new ForbiddenException();
        }
        var filter = category != null ? EnumSet.of(category) : allowed;
        var pageRequest = ApiPage.of(page, size);
        return PageResponse.from(
                repository.findByCategoryInOrderByCreatedAtDesc(filter, pageRequest).map(this::toResponse));
    }

    @Override
    @Transactional
    public FeedbackResponse acknowledge(CustomUserDetails actor, String id) {
        var allowed = allowedCategories(actor.role());
        var entity = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
        if (!allowed.contains(entity.getCategory())) {
            throw new ForbiddenException();
        }
        if (actor.role() == UserRole.ADMIN) {
            entity.setHandledByAdmin(adminRepository.findById(actor.id()).orElseThrow(ResourceNotFoundException::new));
        } else {
            entity.setHandledByManager(
                    managerRepository.findById(actor.id()).orElseThrow(ResourceNotFoundException::new));
        }
        entity.setStatus(entity.getStatus() == FeedbackStatus.REVIEWED
                ? FeedbackStatus.RESOLVED
                : FeedbackStatus.REVIEWED);
        return toResponse(repository.save(entity));
    }

    private EnumSet<FeedbackCategory> allowedCategories(UserRole role) {
        return switch (role) {
            case ADMIN -> EnumSet.of(FeedbackCategory.AI, FeedbackCategory.SYSTEM);
            case MANAGER -> EnumSet.of(FeedbackCategory.CAREGIVER);
            default -> throw new ForbiddenException();
        };
    }

    private FeedbackResponse toResponse(Feedback entity) {
        return new FeedbackResponse(
                entity.getId(),
                entity.getCategory(),
                entity.getSenderType(),
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getContent());
    }
}
