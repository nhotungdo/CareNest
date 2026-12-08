package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.ElderResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.Camera;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.repository.CameraRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ElderService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ElderServiceImpl implements ElderService {
    private final ElderRepository repository;
    private final CameraRepository cameraRepository;
    private final SmartwatchRepository smartwatchRepository;

    @Override
    public PageResponse<ElderResponse> list(CustomUserDetails actor, int page, int size) {
        var pageRequest = ApiPage.of(page, size);
        var elders = switch (actor.role()) {
            case FAMILY_MEMBER -> repository.findByFamilyMember_Id(actor.id(), pageRequest);
            case STAFF -> repository.findByAssignedStaff_Id(actor.id(), pageRequest);
            case MANAGER -> repository.findByManagedByManager_Id(actor.id(), pageRequest);
            default -> throw new ForbiddenException();
        };
        return PageResponse.from(elders.map(this::toResponse));
    }

    private ElderResponse toResponse(Elder entity) {
        var family = entity.getFamilyMember();
        var cameras = cameraRepository.findByElder_Id(entity.getId(), PageRequest.of(0, 1));
        Camera camera = cameras != null ? cameras.stream().findFirst().orElse(null) : null;
        var watchOpt = smartwatchRepository.findByElder_Id(entity.getId());
        Smartwatch smartwatch = watchOpt != null ? watchOpt.orElse(null) : null;
        return new ElderResponse(
                entity.getId(),
                entity.getFullName(),
                entity.getGender(),
                entity.getProfileStatus(),
                entity.getDateOfBirth(),
                entity.getRelationshipWithFamily(),
                entity.getHomeAddress(),
                entity.getLocalEmergencyPhone(),
                family != null ? family.getFullName() : null,
                family != null ? family.getPhone() : null,
                camera != null ? camera.getSerialNumber() : null,
                camera != null ? camera.getRoomName() : null,
                smartwatch != null ? smartwatch.getSerialNumber() : null);
    }
}
