package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.ElderManagementRequest;
import com.carenest.backend.dto.request.ElderUpsertRequest;
import com.carenest.backend.dto.request.EmergencyContactRequest;
import com.carenest.backend.dto.response.ElderResponse;
import com.carenest.backend.dto.response.EmergencyContactResponse;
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
import com.carenest.backend.security.VietnameseNameValidator;
import com.carenest.backend.service.ElderService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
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
    private final ObjectMapper objectMapper;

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
        if (actor.role() == UserRole.FAMILY_MEMBER) {
            FamilyMember family = familyMembers.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
            Elder elder = new Elder();
            elder.setFamilyMember(family);
            applyElderFields(elder, request, family.getPhone(), false);
            elder.setProfileStatus(ElderProfileStatus.ACTIVE);
            return toResponse(repository.save(elder));
        }

        if (actor.role() == UserRole.MANAGER) {
            if (request.familyMemberId() == null || request.familyMemberId().isBlank()) {
                throw new IllegalArgumentException("Vui lòng chọn tài khoản Gia đình liên kết cho Người cao tuổi");
            }
            Manager manager = managers.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
            FamilyMember linkedFamily = familyMembers.findById(request.familyMemberId().trim())
                    .orElseThrow(ResourceNotFoundException::new);
            Elder elder = new Elder();
            elder.setManagedByManager(manager);
            elder.setFamilyMember(linkedFamily);

            applyElderFields(elder, request, linkedFamily.getPhone(), true);
            elder.setProfileStatus(request.profileStatus() != null ? request.profileStatus() : ElderProfileStatus.ACTIVE);
            return toResponse(repository.save(elder));
        }

        throw new ForbiddenException();
    }

    @Override
    @Transactional
    public ElderResponse updateByFamily(CustomUserDetails actor, String id, ElderUpsertRequest request) {
        boolean isFamilyOwner = actor.role() == UserRole.FAMILY_MEMBER
                && repository.existsByIdAndFamilyMember_Id(id, actor.id());
        boolean isManager = actor.role() == UserRole.MANAGER;
        if (!isFamilyOwner && !isManager) {
            throw new ForbiddenException();
        }
        Elder elder = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
        if (isManager) {
            Manager manager = managers.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
            elder.setManagedByManager(manager);
            if (request.familyMemberId() != null && !request.familyMemberId().isBlank()) {
                FamilyMember linkedFamily = familyMembers.findById(request.familyMemberId().trim())
                        .orElseThrow(ResourceNotFoundException::new);
                elder.setFamilyMember(linkedFamily);
            }
        }
        String fallbackPhone = elder.getFamilyMember() != null
                ? elder.getFamilyMember().getPhone()
                : elder.getLocalEmergencyPhone();
        applyElderFields(elder, request, fallbackPhone, isManager);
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

        if (request.emergencyContacts() != null) {
            applyEmergencyContacts(elder, request.emergencyContacts(), request.localEmergencyPhone());
        } else if (request.localEmergencyPhone() != null) {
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
            Elder elder,
            ElderUpsertRequest request,
            String fallbackEmergencyPhone,
            boolean allowManagerFields) {
        String validatedName = VietnameseNameValidator.normalizeAndValidate(request.fullName(), "Họ và tên Người cao tuổi");
        elder.setGender(request.gender());
        elder.setFullName(formatElderHonorificName(validatedName, request.gender()));
        elder.setDateOfBirth(request.dateOfBirth());
        elder.setRelationshipWithFamily(
                request.relationshipWithFamily() != null && !request.relationshipWithFamily().isBlank()
                        ? request.relationshipWithFamily().trim()
                        : "Người thân");
        elder.setHomeAddress(request.homeAddress().trim());
        elder.setMedicalHistoryNotes(
                request.medicalHistoryNotes() != null && !request.medicalHistoryNotes().isBlank()
                        ? request.medicalHistoryNotes().trim()
                        : null);

        if (allowManagerFields) {
            if (request.profileStatus() != null) {
                elder.setProfileStatus(request.profileStatus());
            }
            if (request.assignedStaffId() != null) {
                if (request.assignedStaffId().isBlank()) {
                    elder.setAssignedStaff(null);
                } else {
                    Staff staff = staffs.findById(request.assignedStaffId()).orElseThrow(ResourceNotFoundException::new);
                    elder.setAssignedStaff(staff);
                }
            }
        }

        if (request.emergencyContacts() != null) {
            applyEmergencyContacts(elder, request.emergencyContacts(),
                    request.localEmergencyPhone() != null && !request.localEmergencyPhone().isBlank()
                            ? request.localEmergencyPhone()
                            : fallbackEmergencyPhone);
        } else if (request.localEmergencyPhone() != null && !request.localEmergencyPhone().isBlank()) {
            String cleanEmergencyPhone = request.localEmergencyPhone().replaceAll("\\s+", "").trim();
            elder.setLocalEmergencyPhone(cleanEmergencyPhone);
            syncPrimaryContactPhoneIfPresent(elder, cleanEmergencyPhone);
        } else if (elder.getLocalEmergencyPhone() == null && fallbackEmergencyPhone != null) {
            elder.setLocalEmergencyPhone(fallbackEmergencyPhone.replaceAll("\\s+", "").trim());
        }
    }

    private void applyEmergencyContacts(
            Elder elder, List<EmergencyContactRequest> rawContacts, String fallbackPhone) {
        List<EmergencyContactResponse> normalized = new ArrayList<>();
        int primaryIndex = -1;
        for (int i = 0; i < rawContacts.size(); i++) {
            EmergencyContactRequest item = rawContacts.get(i);
            if (item == null || item.name() == null || item.name().isBlank()
                    || item.phone() == null || item.phone().isBlank()) {
                continue;
            }
            boolean isPrimary = Boolean.TRUE.equals(item.isPrimary()) && primaryIndex == -1;
            if (isPrimary) {
                primaryIndex = normalized.size();
            }
            normalized.add(new EmergencyContactResponse(
                    item.name().trim(),
                    item.relationship() != null && !item.relationship().isBlank() ? item.relationship().trim() : "Liên hệ khẩn cấp",
                    item.phone().replaceAll("\\s+", "").trim(),
                    isPrimary,
                    item.note() != null && !item.note().isBlank() ? item.note().trim() : null));
        }
        if (!normalized.isEmpty() && primaryIndex == -1) {
            EmergencyContactResponse first = normalized.get(0);
            normalized.set(0, new EmergencyContactResponse(
                    first.name(), first.relationship(), first.phone(), true, first.note()));
            primaryIndex = 0;
        }
        if (normalized.isEmpty()) {
            elder.setEmergencyContacts(null);
            if (fallbackPhone != null && !fallbackPhone.isBlank()) {
                elder.setLocalEmergencyPhone(fallbackPhone.replaceAll("\\s+", "").trim());
            } else {
                elder.setLocalEmergencyPhone(null);
            }
            return;
        }
        elder.setEmergencyContacts(objectMapper.valueToTree(normalized));
        elder.setLocalEmergencyPhone(normalized.get(primaryIndex).phone());
    }

    private void syncPrimaryContactPhoneIfPresent(Elder elder, String cleanEmergencyPhone) {
        List<EmergencyContactResponse> existing = parseEmergencyContacts(elder.getEmergencyContacts());
        if (existing.isEmpty()) {
            return;
        }
        List<EmergencyContactResponse> updated = new ArrayList<>(existing);
        int idx = 0;
        for (int i = 0; i < updated.size(); i++) {
            if (updated.get(i).isPrimary()) {
                idx = i;
                break;
            }
        }
        EmergencyContactResponse target = updated.get(idx);
        updated.set(idx, new EmergencyContactResponse(
                target.name(), target.relationship(), cleanEmergencyPhone, true, target.note()));
        elder.setEmergencyContacts(objectMapper.valueToTree(updated));
    }

    private List<EmergencyContactResponse> parseEmergencyContacts(JsonNode node) {
        if (node == null || !node.isArray()) {
            return List.of();
        }
        List<EmergencyContactResponse> list = new ArrayList<>();
        for (JsonNode item : node) {
            if (item != null && item.isObject()) {
                String name = item.path("name").asText("").trim();
                String phone = item.path("phone").asText("").trim();
                if (!name.isEmpty() && !phone.isEmpty()) {
                    String rel = item.path("relationship").asText("").trim();
                    boolean primary = item.path("isPrimary").asBoolean(false);
                    String note = item.hasNonNull("note") ? item.path("note").asText("").trim() : null;
                    list.add(new EmergencyContactResponse(
                            name,
                            rel.isEmpty() ? "Liên hệ khẩn cấp" : rel,
                            phone,
                            primary,
                            (note == null || note.isEmpty()) ? null : note));
                }
            }
        }
        return list;
    }

    private List<EmergencyContactResponse> resolveEmergencyContactsForResponse(Elder entity) {
        List<EmergencyContactResponse> parsed = parseEmergencyContacts(entity.getEmergencyContacts());
        if (!parsed.isEmpty()) {
            return parsed;
        }
        List<EmergencyContactResponse> synthesized = new ArrayList<>();
        FamilyMember family = entity.getFamilyMember();
        String localPhone = entity.getLocalEmergencyPhone();
        if (family != null) {
            boolean samePhone = localPhone == null || localPhone.isBlank() || localPhone.equals(family.getPhone());
            synthesized.add(new EmergencyContactResponse(
                    family.getFullName(),
                    entity.getRelationshipWithFamily() != null && !entity.getRelationshipWithFamily().isBlank()
                            ? entity.getRelationshipWithFamily()
                            : "Người thân đại diện",
                    family.getPhone(),
                    true,
                    "Tài khoản Gia đình liên kết"));
            if (!samePhone) {
                synthesized.add(new EmergencyContactResponse(
                        "Liên hệ khẩn cấp tại chỗ",
                        "Y tế / Hỗ trợ địa phương",
                        localPhone,
                        false,
                        "Số điện thoại khẩn cấp tại địa phương"));
            }
        } else if (localPhone != null && !localPhone.isBlank()) {
            synthesized.add(new EmergencyContactResponse(
                    "Liên hệ khẩn cấp chính",
                    "Hỗ trợ khẩn cấp / Y tế",
                    localPhone,
                    true,
                    null));
        }
        return synthesized;
    }

    private ElderResponse toResponse(Elder entity) {
        FamilyMember family = entity.getFamilyMember();
        Manager manager = entity.getManagedByManager();
        Staff staff = entity.getAssignedStaff();
        Camera cam = cameras.findFirstByElder_Id(entity.getId()).orElse(null);
        Smartwatch watch = smartwatches.findByElder_Id(entity.getId()).orElse(null);
        VitalRecord vital = vitalRecords.findFirstByElder_IdOrderByMeasuredAtDesc(entity.getId()).orElse(null);
        List<EmergencyContactResponse> contacts = resolveEmergencyContactsForResponse(entity);
        String familyName = family != null ? family.getFullName() : null;
        String familyPhone = family != null ? family.getPhone() : null;
        String primaryContactName = !contacts.isEmpty() ? contacts.get(0).name() : familyName;
        String primaryContactPhone = !contacts.isEmpty()
                ? contacts.get(0).phone()
                : (familyPhone != null ? familyPhone : entity.getLocalEmergencyPhone());
        String camSerial = cam != null ? cam.getSerialNumber() : null;
        String camRoom = cam != null ? cam.getRoomName() : null;
        return new ElderResponse(
                entity.getId(),
                entity.getFullName(),
                entity.getDateOfBirth(),
                entity.getGender(),
                entity.getRelationshipWithFamily(),
                entity.getHomeAddress(),
                entity.getMedicalHistoryNotes(),
                entity.getLocalEmergencyPhone(),
                entity.getProfileStatus(),
                family != null ? family.getId() : null,
                familyName,
                familyPhone,
                familyName != null ? familyName : primaryContactName,
                familyPhone != null ? familyPhone : primaryContactPhone,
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
                entity.getCreatedAt(),
                contacts);
    }
}
