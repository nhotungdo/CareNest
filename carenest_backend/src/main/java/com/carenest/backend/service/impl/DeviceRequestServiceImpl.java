package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.DeviceRequestCreateRequest;
import com.carenest.backend.dto.response.DeviceRequestResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.DeviceRequest;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.enums.DeviceRequestStatus;
import com.carenest.backend.enums.DeviceRequestType;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.DeviceRequestRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.FamilyMemberRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.DeviceRequestService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DeviceRequestServiceImpl implements DeviceRequestService {
    private final DeviceRequestRepository repository;
    private final ElderRepository elders;
    private final FamilyMemberRepository familyMembers;

    @Override
    public PageResponse<DeviceRequestResponse> list(CustomUserDetails actor, int page, int size) {
        if (actor == null) {
            throw new ForbiddenException();
        }
        var pageRequest = ApiPage.of(page, size);
        if (actor.role() == UserRole.ADMIN) {
            return PageResponse.from(
                    repository.findAllByOrderByCreatedAtDesc(pageRequest).map(this::toResponse));
        }
        if (actor.role() == UserRole.FAMILY_MEMBER) {
            return PageResponse.from(
                    repository.findByFamilyMember_IdOrderByCreatedAtDesc(actor.id(), pageRequest)
                            .map(this::toResponse));
        }
        if (actor.role() == UserRole.ELDER) {
            return PageResponse.from(
                    repository.findByElder_IdOrderByCreatedAtDesc(actor.id(), pageRequest)
                            .map(this::toResponse));
        }
        throw new ForbiddenException();
    }

    @Override
    @Transactional
    public DeviceRequestResponse create(CustomUserDetails actor, DeviceRequestCreateRequest request) {
        if (actor == null || (actor.role() != UserRole.FAMILY_MEMBER && actor.role() != UserRole.ELDER)) {
            throw new ForbiddenException();
        }
        FamilyMember guardian = null;
        Elder elder;
        String fallbackPhone;
        if (actor.role() == UserRole.FAMILY_MEMBER) {
            guardian = familyMembers.findById(actor.id())
                    .orElseThrow(ResourceNotFoundException::new);
            elder = resolveGuardianElder(actor.id(), request.elderId());
            fallbackPhone = guardian.getPhone();
        } else {
            elder = elders.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
            fallbackPhone = elder.getPhone() != null && !elder.getPhone().isBlank()
                    ? elder.getPhone()
                    : elder.getLocalEmergencyPhone();
        }
        String address = elder.getHomeAddress() != null && !elder.getHomeAddress().isBlank()
                ? elder.getHomeAddress().trim()
                : "Chưa cập nhật địa chỉ";
        String phone = request.contactPhone() != null && !request.contactPhone().isBlank()
                ? request.contactPhone().trim()
                : fallbackPhone;

        DeviceRequest entity = new DeviceRequest();
        entity.setElder(elder);
        entity.setFamilyMember(guardian);
        entity.setDeviceType(request.deviceType() != null ? request.deviceType() : DeviceRequestType.SMARTWATCH);
        entity.setIssueSummary(request.issueSummary() != null && !request.issueSummary().isBlank()
                ? request.issueSummary().trim()
                : null);
        entity.setDescription(request.description().trim());
        entity.setContactPhone(phone);
        entity.setElderAddress(address);
        entity.setStatus(DeviceRequestStatus.PENDING);
        return toResponse(repository.save(entity));
    }

    @Override
    @Transactional
    public void deleteResolved(CustomUserDetails actor, String id) {
        if (actor == null || actor.role() != UserRole.ADMIN) {
            throw new ForbiddenException();
        }
        DeviceRequest entity = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
        repository.delete(entity);
    }

    private Elder resolveGuardianElder(String familyMemberId, String requestedElderId) {
        if (requestedElderId != null && !requestedElderId.isBlank()) {
            String elderId = requestedElderId.trim();
            if (!elders.existsByIdAndGuardianId(elderId, familyMemberId)) {
                throw new ForbiddenException();
            }
            return elders.findById(elderId).orElseThrow(ResourceNotFoundException::new);
        }
        List<Elder> linked = elders.findAllByGuardianId(familyMemberId);
        if (linked.isEmpty()) {
            throw new BadRequestException("Tài khoản Người giám hộ chưa có hồ sơ Người cao tuổi liên kết");
        }
        return linked.getFirst();
    }

    private DeviceRequestResponse toResponse(DeviceRequest entity) {
        Elder elder = entity.getElder();
        FamilyMember guardian = entity.getFamilyMember();
        String address = entity.getElderAddress();
        if ((address == null || address.isBlank()) && elder != null) {
            address = elder.getHomeAddress();
        }
        return new DeviceRequestResponse(
                entity.getId(),
                elder != null ? elder.getId() : null,
                elder != null ? elder.getFullName() : null,
                address,
                guardian != null ? guardian.getId() : null,
                guardian != null ? guardian.getFullName() : null,
                guardian != null ? guardian.getPhone() : null,
                entity.getContactPhone(),
                entity.getDeviceType(),
                entity.getIssueSummary(),
                entity.getDescription(),
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getResolvedAt());
    }
}
