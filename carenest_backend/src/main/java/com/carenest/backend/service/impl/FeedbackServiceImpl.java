package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.FeedbackCreateRequest;
import com.carenest.backend.dto.request.FeedbackResolveRequest;
import com.carenest.backend.dto.response.FeedbackResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.Admin;
import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Feedback;
import com.carenest.backend.entity.Manager;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.enums.FeedbackCategory;
import com.carenest.backend.enums.FeedbackSenderType;
import com.carenest.backend.enums.FeedbackStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.AdminRepository;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.FamilyMemberRepository;
import com.carenest.backend.repository.FeedbackRepository;
import com.carenest.backend.repository.ManagerRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.FeedbackService;
import java.time.LocalDateTime;
import java.util.EnumSet;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FeedbackServiceImpl implements FeedbackService {
    private final FeedbackRepository repository;
    private final AdminRepository adminRepository;
    private final ManagerRepository managerRepository;
    private final FamilyMemberRepository familyMembers;
    private final CaregiverRepository caregivers;
    private final StaffRepository staffs;

    @Autowired(required = false)
    private FeedbackSheetArchiveService archiveSheetService;

    @Autowired(required = false)
    private ElderRepository elders;

    void setArchiveSheetService(FeedbackSheetArchiveService archiveSheetService) {
        this.archiveSheetService = archiveSheetService;
    }

    @Override
    public FeedbackResponse get(CustomUserDetails actor, String id) {
        var allowed = allowedCategories(actor.role());
        var entity = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
        if (!allowed.contains(entity.getCategory())) {
            throw new ForbiddenException();
        }
        return toResponse(entity);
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
    public FeedbackResponse create(CustomUserDetails actor, FeedbackCreateRequest request) {
        if (actor == null) {
            throw new ForbiddenException();
        }
        FeedbackSenderType senderType = switch (actor.role()) {
            case FAMILY_MEMBER -> FeedbackSenderType.FAMILY_MEMBER;
            case ELDER -> FeedbackSenderType.ELDER;
            case CAREGIVER -> FeedbackSenderType.CAREGIVER;
            case STAFF -> FeedbackSenderType.STAFF;
            default -> throw new ForbiddenException();
        };
        Feedback entity = new Feedback();
        entity.setCategory(request.category() != null ? request.category() : FeedbackCategory.SYSTEM);
        entity.setSenderType(senderType);
        entity.setSenderId(actor.id());
        entity.setContent(request.content().trim());
        entity.setStatus(FeedbackStatus.NEW);
        return toResponse(repository.save(entity));
    }

    @Override
    @Transactional
    public FeedbackResponse acknowledge(CustomUserDetails actor, String id, FeedbackResolveRequest request) {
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
        FeedbackStatus nextStatus;
        if (request != null && request.status() != null) {
            nextStatus = request.status();
        } else {
            nextStatus = entity.getStatus() == FeedbackStatus.REVIEWED
                    ? FeedbackStatus.RESOLVED
                    : FeedbackStatus.REVIEWED;
        }
        entity.setStatus(nextStatus);
        if (request != null && request.resolutionNote() != null) {
            String cleanNote = request.resolutionNote().trim();
            entity.setResolutionNote(cleanNote.isEmpty() ? null : cleanNote);
        }
        if (nextStatus == FeedbackStatus.RESOLVED || nextStatus == FeedbackStatus.REVIEWED) {
            entity.setResolvedAt(LocalDateTime.now());
        }
        return toResponse(repository.save(entity));
    }

    @Override
    @Transactional
    public void deleteResolved(CustomUserDetails actor, String id) {
        if (actor == null) {
            throw new ForbiddenException();
        }
        var allowed = allowedCategories(actor.role());
        var entity = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
        if (!allowed.contains(entity.getCategory())) {
            throw new ForbiddenException();
        }
        if (archiveSheetService != null) {
            String handlerName = resolveHandlerName(actor, entity);
            String details = entity.getContent() != null ? entity.getContent().trim() : "";
            if (entity.getResolutionNote() != null && !entity.getResolutionNote().isBlank()) {
                details = details.isEmpty()
                        ? "Ghi chú xử lý: " + entity.getResolutionNote().trim()
                        : details + " | Ghi chú xử lý: " + entity.getResolutionNote().trim();
            }
            archiveSheetService.appendFeedback(new FeedbackSheetArchiveService.FeedbackArchiveRow(
                    entity.getId(),
                    FeedbackSheetArchiveService.formatFeedbackCategory(entity.getCategory()),
                    entity.getSenderId(),
                    resolveSenderName(entity),
                    details,
                    FeedbackSheetArchiveService.formatStatus(FeedbackStatus.RESOLVED),
                    FeedbackSheetArchiveService.formatHandlerWithRole(handlerName, actor.role())));
        }
        repository.delete(entity);
    }

    @Override
    public byte[] downloadArchiveSheet(CustomUserDetails actor) {
        if (actor == null) {
            throw new ForbiddenException();
        }
        allowedCategories(actor.role());
        if (archiveSheetService == null) {
            throw new BadRequestException("Dịch vụ lưu trữ sheet feedback trên Docker chưa được kích hoạt");
        }
        return archiveSheetService.downloadArchiveSheet();
    }

    private String resolveHandlerName(CustomUserDetails actor, Feedback entity) {
        if (actor.role() == UserRole.ADMIN) {
            String fromDb = adminRepository.findById(actor.id())
                    .map(Admin::getFullName)
                    .filter(name -> name != null && !name.isBlank())
                    .orElse(null);
            if (fromDb != null) {
                return fromDb;
            }
            if (entity.getHandledByAdmin() != null && entity.getHandledByAdmin().getFullName() != null) {
                return entity.getHandledByAdmin().getFullName();
            }
        } else if (actor.role() == UserRole.MANAGER) {
            String fromDb = managerRepository.findById(actor.id())
                    .map(Manager::getFullName)
                    .filter(name -> name != null && !name.isBlank())
                    .orElse(null);
            if (fromDb != null) {
                return fromDb;
            }
            if (entity.getHandledByManager() != null && entity.getHandledByManager().getFullName() != null) {
                return entity.getHandledByManager().getFullName();
            }
        }
        if (actor.fullName() != null && !actor.fullName().isBlank()) {
            return actor.fullName();
        }
        return actor.id();
    }

    private EnumSet<FeedbackCategory> allowedCategories(UserRole role) {
        return switch (role) {
            case ADMIN -> EnumSet.of(FeedbackCategory.AI, FeedbackCategory.SYSTEM);
            case MANAGER -> EnumSet.of(FeedbackCategory.CAREGIVER);
            default -> throw new ForbiddenException();
        };
    }

    private String resolveSenderName(Feedback entity) {
        if (entity.getSenderId() == null || entity.getSenderType() == null) {
            return null;
        }
        return switch (entity.getSenderType()) {
            case FAMILY_MEMBER -> familyMembers.findById(entity.getSenderId())
                    .map(FamilyMember::getFullName)
                    .orElse("Người giám hộ");
            case ELDER -> elders != null
                    ? elders.findById(entity.getSenderId())
                            .map(Elder::getFullName)
                            .orElse("Người cao tuổi")
                    : "Người cao tuổi";
            case CAREGIVER -> caregivers.findById(entity.getSenderId())
                    .map(Caregiver::getFullName)
                    .orElse("Người chăm sóc");
            case STAFF -> staffs.findById(entity.getSenderId())
                    .map(Staff::getFullName)
                    .orElse("Nhân viên Staff");
        };
    }

    private FeedbackResponse toResponse(Feedback entity) {
        String handlerName = null;
        if (entity.getHandledByAdmin() != null) {
            handlerName = entity.getHandledByAdmin().getFullName();
        } else if (entity.getHandledByManager() != null) {
            handlerName = entity.getHandledByManager().getFullName();
        }
        return new FeedbackResponse(
                entity.getId(),
                entity.getCategory(),
                entity.getSenderType(),
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getContent(),
                entity.getSenderId(),
                resolveSenderName(entity),
                entity.getResolutionNote(),
                handlerName,
                entity.getResolvedAt());
    }
}
