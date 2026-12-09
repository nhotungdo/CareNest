package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.ElderManagementRequest;
import com.carenest.backend.dto.request.ElderUpsertRequest;
import com.carenest.backend.dto.response.ElderResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.Camera;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Manager;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.entity.VitalRecord;
import com.carenest.backend.enums.ElderProfileStatus;
import com.carenest.backend.enums.Gender;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.CameraRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.FamilyMemberRepository;
import com.carenest.backend.repository.ManagerRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.repository.VitalRecordRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ElderService;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ElderServiceImpl implements ElderService {
    private final ElderRepository repository;
    private final FamilyMemberRepository familyMembers;
    private final ManagerRepository managers;
    private final StaffRepository staffs;
    private final CameraRepository cameras;
    private final SmartwatchRepository smartwatches;
    private final VitalRecordRepository vitalRecords;

    public static String formatElderHonorificName(String rawName, Gender gender) {
        if (rawName == null) {
            return "";
        }
        String trimmed = rawName.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        String stripped = trimmed;
        if (lower.startsWith("ông ")) {
            stripped = trimmed.substring(4).trim();
        } else if (lower.startsWith("bà ")) {
            stripped = trimmed.substring(3).trim();
        } else if (lower.startsWith("bác ")) {
            stripped = trimmed.substring(4).trim();
        }
        if (stripped.isEmpty()) {
            stripped = trimmed;
        }
        if (gender == Gender.MALE) {
            return "Ông " + stripped;
        }
        if (gender == Gender.FEMALE) {
            return "Bà " + stripped;
        }
        return stripped;
    }

    @Override
    public PageResponse<ElderResponse> list(CustomUserDetails actor, int page, int size) {
        var pageRequest = ApiPage.of(page, size);
        Page<Elder> elders = switch (actor.role()) {
            case FAMILY_MEMBER -> repository.findByFamilyMember_Id(actor.id(), pageRequest);
            case ELDER -> repository.findById(actor.id())
                    .map(e -> (Page<Elder>) new PageImpl<>(List.of(e), pageRequest, 1))
                    .orElseGet(() -> Page.empty(pageRequest));
            case STAFF -> repository.findByAssignedStaff_Id(actor.id(), pageRequest);
            case MANAGER -> repository.findAll(pageRequest);
            default -> throw new ForbiddenException();
        };
        return PageResponse.from(elders.map(this::toResponse));
    }

    @Override
    public ElderResponse get(CustomUserDetails actor, String id) {
        switch (actor.role()) {
            case FAMILY_MEMBER -> {
                if (!repository.existsByIdAndFamilyMember_Id(id, actor.id())) {
                    throw new ForbiddenException();
                }
            }
            case ELDER -> {
                if (!actor.id().equals(id)) {
                    throw new ForbiddenException();
                }
            }
            case STAFF -> {
                if (!repository.existsByIdAndAssignedStaff_Id(id, actor.id())) {
                    throw new ForbiddenException();
                }
            }
            case MANAGER -> {
                // Manager may inspect any elder profile
            }
            default -> throw new ForbiddenException();
        }
        return repository.findById(id).map(this::toResponse).orElseThrow(ResourceNotFoundException::new);
    }

    @Override
    @Transactional
    public ElderResponse create(CustomUserDetails actor, ElderUpsertRequest request) {
        if (actor.role() != UserRole.FAMILY_MEMBER) {
            throw new ForbiddenException();
        }
        FamilyMember family = familyMembers.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
        Elder elder = new Elder();
        elder.setFamilyMember(family);
        applyElderFields(elder, request, family.getPhone(), false);
        elder.setProfileStatus(ElderProfileStatus.ACTIVE);
        return toResponse(repository.save(elder));
    }

    @Override
    @Transactional
    public ElderResponse updateByFamily(CustomUserDetails actor, String id, ElderUpsertRequest request) {
        boolean isSoloSelf = actor.role() == UserRole.ELDER && actor.id().equals(id);
        boolean isFamilyOwner = actor.role() == UserRole.FAMILY_MEMBER
                && repository.existsByIdAndFamilyMember_Id(id, actor.id());
        if (!isSoloSelf && !isFamilyOwner) {
            throw new ForbiddenException();
        }
        Elder elder = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
        String fallbackPhone = elder.getFamilyMember() != null
                ? elder.getFamilyMember().getPhone()
                : elder.getPhone();
        applyElderFields(elder, request, fallbackPhone, isSoloSelf);
        return toResponse(repository.save(elder));
    }

    @Override
    @Transactional
    public ElderResponse updateManagement(CustomUserDetails actor, String id, ElderManagementRequest request) {
        if (actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }
        Manager manager = managers.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
        Elder elder = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
        elder.setManagedByManager(manager);

        if (request.localEmergencyPhone() != null) {
            String trimmed = request.localEmergencyPhone().replaceAll("\\s+", "").trim();
            elder.setLocalEmergencyPhone(trimmed.isEmpty() ? null : trimmed);
        }
        if (request.assignedStaffId() != null) {
            if (request.assignedStaffId().isBlank()) {
                elder.setAssignedStaff(null);
            } else {
                Staff staff = staffs.findById(request.assignedStaffId()).orElseThrow(ResourceNotFoundException::new);
                elder.setAssignedStaff(staff);
            }
        }
        if (request.profileStatus() != null) {
            elder.setProfileStatus(request.profileStatus());
        }
        return toResponse(repository.save(elder));
    }

    private void applyElderFields(
            Elder elder, ElderUpsertRequest request, String fallbackEmergencyPhone, boolean allowPhoneUpdate) {
        elder.setGender(request.gender());
        elder.setFullName(formatElderHonorificName(request.fullName(), request.gender()));
        elder.setDateOfBirth(request.dateOfBirth());
        elder.setRelationshipWithFamily(
                request.relationshipWithFamily() != null && !request.relationshipWithFamily().isBlank()
                        ? request.relationshipWithFamily().trim()
                        : null);
        elder.setHomeAddress(request.homeAddress().trim());
        elder.setMedicalHistoryNotes(
                request.medicalHistoryNotes() != null && !request.medicalHistoryNotes().isBlank()
                        ? request.medicalHistoryNotes().trim()
                        : null);

        if (allowPhoneUpdate && request.phone() != null && !request.phone().isBlank()) {
            String newPhone = request.phone().trim();
            if ((elder.getId() == null ? repository.existsByPhone(newPhone)
                    : repository.existsByPhoneAndIdNot(newPhone, elder.getId()))
                    || familyMembers.existsByPhone(newPhone)) {
                throw new ConflictException();
            }
            elder.setPhone(newPhone);
        }

        if (request.localEmergencyPhone() != null && !request.localEmergencyPhone().isBlank()) {
            elder.setLocalEmergencyPhone(request.localEmergencyPhone().replaceAll("\\s+", "").trim());
        } else if (elder.getLocalEmergencyPhone() == null) {
            elder.setLocalEmergencyPhone(fallbackEmergencyPhone);
        }
    }

    private ElderResponse toResponse(Elder entity) {
        FamilyMember family = entity.getFamilyMember();
        Manager manager = entity.getManagedByManager();
        Staff staff = entity.getAssignedStaff();
        Camera cam = cameras.findFirstByElder_Id(entity.getId()).orElse(null);
        Smartwatch watch = smartwatches.findByElder_Id(entity.getId()).orElse(null);
        VitalRecord vital = vitalRecords.findFirstByElder_IdOrderByMeasuredAtDesc(entity.getId()).orElse(null);
        String familyName = family != null ? family.getFullName() : null;
        String familyPhone = family != null ? family.getPhone() : null;
        String camSerial = cam != null ? cam.getSerialNumber() : null;
        String camRoom = cam != null ? cam.getRoomName() : null;
        return new ElderResponse(
                entity.getId(),
                entity.getFullName(),
                entity.getPhone(),
                entity.getDateOfBirth(),
                entity.getGender(),
                entity.getRelationshipWithFamily(),
                entity.getHomeAddress(),
                entity.getMedicalHistoryNotes(),
                entity.getLocalEmergencyPhone(),
                entity.getProfileStatus(),
                family == null,
                family != null ? family.getId() : null,
                familyName,
                familyPhone,
                familyName,
                familyPhone,
                manager != null ? manager.getId() : null,
                staff != null ? staff.getId() : null,
                staff != null ? staff.getFullName() : null,
                camSerial,
                camRoom,
                camSerial,
                camRoom,
                watch != null ? watch.getSerialNumber() : null,
                vital != null ? vital.getHeartRate() : null,
                vital != null ? vital.getSpo2() : null,
                watch != null ? watch.getBatteryPercent() : null,
                watch != null ? watch.getIsConnected() : null,
                entity.getCreatedAt());
    }
}
