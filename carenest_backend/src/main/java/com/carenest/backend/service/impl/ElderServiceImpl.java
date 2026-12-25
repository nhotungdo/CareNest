package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.ElderGuardianLinkRequest;
import com.carenest.backend.dto.request.ElderManagementRequest;
import com.carenest.backend.dto.request.ElderUpsertRequest;
import com.carenest.backend.dto.request.EmergencyContactRequest;
import com.carenest.backend.dto.response.ElderResponse;
import com.carenest.backend.dto.response.EmergencyContactResponse;
import com.carenest.backend.dto.response.GuardianLinkResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.ElderGuardian;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Manager;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.entity.StaffElderAssignment;
import com.carenest.backend.entity.VitalRecord;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.ElderProfileStatus;
import com.carenest.backend.enums.Gender;
import com.carenest.backend.enums.ShiftStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.ElderGuardianRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.FamilyMemberRepository;
import com.carenest.backend.repository.ManagerRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.repository.StaffElderAssignmentRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.repository.VitalRecordRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.VietnameseNameValidator;
import com.carenest.backend.service.ElderService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ElderServiceImpl implements ElderService {
    private static final List<ShiftStatus> OPEN_SHIFT_STATUSES =
            List.of(ShiftStatus.ACTIVE, ShiftStatus.SCHEDULED);

    private final ElderRepository repository;
    private final CareLocationStore careLocations;
    private final ElderGuardianRepository elderGuardians;
    private final FamilyMemberRepository familyMembers;
    private final ManagerRepository managers;
    private final StaffRepository staffs;
    private final SmartwatchRepository smartwatches;
    private final VitalRecordRepository vitalRecords;
    private final ObjectMapper objectMapper;

    @Autowired(required = false)
    private StaffElderAssignmentRepository staffElderAssignments;

    public static String formatElderHonorificName(String rawName, Gender gender) {
        if (rawName == null) {
            return "";
        }
        String trimmed = rawName.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        while (lower.startsWith("ông ")
                || lower.startsWith("bà ")
                || lower.startsWith("bác ")
                || lower.startsWith("cụ ")) {
            int spaceIdx = trimmed.indexOf(' ');
            trimmed = spaceIdx >= 0 ? trimmed.substring(spaceIdx + 1).trim() : "";
            lower = trimmed.toLowerCase(Locale.ROOT);
        }
        String stripped = trimmed;
        if (stripped.isEmpty()) {
            stripped = rawName.trim();
        }
        if (gender == Gender.MALE) {
            return "Ông " + stripped;
        }
        if (gender == Gender.FEMALE) {
            return "Bà " + stripped;
        }
        return stripped;
    }

    public static String normalizeCoreNameForMatch(String rawName) {
        if (rawName == null) {
            return "";
        }
        String normalized = Normalizer.normalize(rawName, Normalizer.Form.NFC)
                .replace('.', ' ')
                .replaceAll("\\s+", " ")
                .trim()
                .toLowerCase(Locale.ROOT);
        while (normalized.startsWith("ông ")
                || normalized.startsWith("bà ")
                || normalized.startsWith("bác ")
                || normalized.startsWith("cụ ")) {
            int spaceIdx = normalized.indexOf(' ');
            normalized = spaceIdx >= 0 ? normalized.substring(spaceIdx + 1).trim() : "";
        }
        return normalized;
    }

    public static Optional<Elder> findExistingMatch(ElderRepository elders, String rawName, LocalDate dob) {
        if (elders == null || dob == null || rawName == null) {
            return Optional.empty();
        }
        String targetCoreName = normalizeCoreNameForMatch(rawName);
        if (targetCoreName.isEmpty()) {
            return Optional.empty();
        }
        List<Elder> candidates = elders.findByDateOfBirth(dob);
        if (candidates == null || candidates.isEmpty()) {
            return Optional.empty();
        }
        return candidates.stream()
                .filter(candidate -> candidate != null
                        && targetCoreName.equals(normalizeCoreNameForMatch(candidate.getFullName())))
                .findFirst();
    }

    public static void mergeRegistrationDetailsIntoExistingElder(
            Elder existingElder,
            String homeAddress,
            String medicalHistoryNotes,
            String localEmergencyPhone) {
        if ((existingElder.getHomeAddress() == null
                || existingElder.getHomeAddress().isBlank()
                || "Chưa cập nhật địa chỉ".equalsIgnoreCase(existingElder.getHomeAddress().trim()))
                && homeAddress != null && !homeAddress.isBlank()) {
            existingElder.setHomeAddress(homeAddress.trim());
        }
        if ((existingElder.getMedicalHistoryNotes() == null || existingElder.getMedicalHistoryNotes().isBlank())
                && medicalHistoryNotes != null && !medicalHistoryNotes.isBlank()) {
            existingElder.setMedicalHistoryNotes(medicalHistoryNotes.trim());
        }
        if ((existingElder.getLocalEmergencyPhone() == null || existingElder.getLocalEmergencyPhone().isBlank())
                && localEmergencyPhone != null && !localEmergencyPhone.isBlank()) {
            existingElder.setLocalEmergencyPhone(localEmergencyPhone.replaceAll("\\s+", "").trim());
        }
    }

    @Override
    public PageResponse<ElderResponse> list(CustomUserDetails actor, int page, int size) {
        var pageRequest = ApiPage.of(page, size);
        Page<Elder> elders = switch (actor.role()) {
            case FAMILY_MEMBER -> repository.findByGuardianId(actor.id(), pageRequest);
            case ELDER -> repository.findById(actor.id())
                    .<Page<Elder>>map(e -> new org.springframework.data.domain.PageImpl<>(List.of(e), pageRequest, 1))
                    .orElseGet(() -> Page.empty(pageRequest));
            case STAFF -> repository.findAccessibleByStaff(actor.id(), OPEN_SHIFT_STATUSES, pageRequest);
            case MANAGER, ADMIN -> repository.findAll(pageRequest);
            default -> throw new ForbiddenException();
        };
        return PageResponse.from(elders.map(this::toResponse));
    }

    @Override
    public ElderResponse get(CustomUserDetails actor, String id) {
        switch (actor.role()) {
            case FAMILY_MEMBER -> {
                if (!repository.existsByIdAndGuardianId(id, actor.id())) {
                    throw new ForbiddenException();
                }
            }
            case ELDER -> {
                if (!id.equals(actor.id())) {
                    throw new ForbiddenException();
                }
            }
            case STAFF -> {
                if (!repository.existsAccessibleByStaff(id, actor.id(), OPEN_SHIFT_STATUSES)) {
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
            FamilyMember guardian = familyMembers.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
            String validatedName = VietnameseNameValidator.normalizeAndValidate(
                    request.fullName(), "Họ và tên Người cao tuổi");
            Elder existingElder = findExistingMatch(repository, validatedName, request.dateOfBirth()).orElse(null);
            String rel = nonBlankOrDefault(request.relationshipWithFamily(), "Người giám hộ");
            if (existingElder != null) {
                boolean primaryMissing = resolveGuardianLinks(existingElder).stream()
                        .noneMatch(ElderGuardian::isPrimary);
                existingElder.linkGuardian(guardian, rel, primaryMissing);
                linkAdditionalGuardiansByPhone(existingElder, request.coGuardianPhones(), guardian.getPhone());
                mergeRegistrationDetailsIntoExistingElder(
                        existingElder,
                        request.homeAddress(),
                        request.medicalHistoryNotes(),
                        request.localEmergencyPhone());
                assignPhoneIfAbsent(existingElder, request.phone());
                return toResponse(repository.save(existingElder));
            }
            Elder elder = new Elder();
            managers.findFirstByAccountStatusOrderByCreatedAtAscIdAsc(AccountStatus.ACTIVE)
                    .ifPresent(elder::setManagedByManager);
            elder.linkGuardian(guardian, rel, true);
            linkAdditionalGuardiansByPhone(elder, request.coGuardianPhones(), guardian.getPhone());
            applyElderFields(elder, request, guardian.getPhone(), false);
            elder.setProfileStatus(ElderProfileStatus.ACTIVE);
            repository.save(elder);
            saveHomePoint(elder, request);
            return toResponse(elder);
        }

        if (actor.role() == UserRole.MANAGER) {
            if (request.familyMemberId() == null || request.familyMemberId().isBlank()) {
                throw new BadRequestException("Vui lòng chọn tài khoản Người giám hộ liên kết cho Người cao tuổi");
            }
            Manager manager = managers.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
            FamilyMember linkedGuardian = familyMembers.findById(request.familyMemberId().trim())
                    .orElseThrow(ResourceNotFoundException::new);
            String validatedName = VietnameseNameValidator.normalizeAndValidate(
                    request.fullName(), "Họ và tên Người cao tuổi");
            Elder existingElder = findExistingMatch(repository, validatedName, request.dateOfBirth()).orElse(null);
            String rel = nonBlankOrDefault(request.relationshipWithFamily(), "Người giám hộ");
            if (existingElder != null) {
                if (existingElder.getManagedByManager() == null) {
                    existingElder.setManagedByManager(manager);
                }
                boolean primaryMissing = resolveGuardianLinks(existingElder).stream()
                        .noneMatch(ElderGuardian::isPrimary);
                existingElder.linkGuardian(linkedGuardian, rel, primaryMissing);
                linkAdditionalGuardiansByPhone(existingElder, request.coGuardianPhones(), linkedGuardian.getPhone());
                mergeRegistrationDetailsIntoExistingElder(
                        existingElder,
                        request.homeAddress(),
                        request.medicalHistoryNotes(),
                        request.localEmergencyPhone());
                assignPhoneIfAbsent(existingElder, request.phone());
                if (existingElder.getAssignedStaff() == null
                        && request.assignedStaffId() != null && !request.assignedStaffId().isBlank()) {
                    Staff staff = staffs.findById(request.assignedStaffId()).orElseThrow(ResourceNotFoundException::new);
                    existingElder.setAssignedStaff(staff);
                }
                return toResponse(repository.save(existingElder));
            }
            Elder elder = new Elder();
            elder.setManagedByManager(manager);
            elder.linkGuardian(linkedGuardian, rel, true);
            linkAdditionalGuardiansByPhone(elder, request.coGuardianPhones(), linkedGuardian.getPhone());

            applyElderFields(elder, request, linkedGuardian.getPhone(), true);
            elder.setProfileStatus(request.profileStatus() != null ? request.profileStatus() : ElderProfileStatus.ACTIVE);
            return toResponse(repository.save(elder));
        }

        throw new ForbiddenException();
    }

    @Override
    @Transactional
    public ElderResponse updateByFamily(CustomUserDetails actor, String id, ElderUpsertRequest request) {
        boolean isFamilyOwner = actor.role() == UserRole.FAMILY_MEMBER
                && repository.existsByIdAndGuardianId(id, actor.id());
        boolean isSelfElder = actor.role() == UserRole.ELDER && id.equals(actor.id());
        boolean isManager = actor.role() == UserRole.MANAGER;
        if (!isFamilyOwner && !isSelfElder && !isManager) {
            throw new ForbiddenException();
        }
        Elder elder = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
        if (isManager) {
            Manager manager = managers.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
            elder.setManagedByManager(manager);
            if (request.familyMemberId() != null && !request.familyMemberId().isBlank()) {
                FamilyMember linkedGuardian = familyMembers.findById(request.familyMemberId().trim())
                        .orElseThrow(ResourceNotFoundException::new);
                setPrimaryGuardian(elder, linkedGuardian, request.relationshipWithFamily());
            }
        }
        linkAdditionalGuardiansByPhone(elder, request.coGuardianPhones(), null);
        FamilyMember primary = elder.primaryGuardian();
        String fallbackPhone = primary != null
                ? primary.getPhone()
                : (elder.getPhone() != null && !elder.getPhone().isBlank()
                        ? elder.getPhone()
                        : elder.getLocalEmergencyPhone());
        applyElderFields(elder, request, fallbackPhone, isManager);
        if (isSelfElder && elder.getGuardians().isEmpty()) {
            elder.setRelationshipWithFamily(null);
        }
        repository.save(elder);
        if (isFamilyOwner || isSelfElder) {
            saveHomePoint(elder, request);
        }
        return toResponse(elder);
    }

    private void saveHomePoint(Elder elder, ElderUpsertRequest request) {
        if (request.homePoint() != null) {
            careLocations.save(CareLocationStore.HOME, elder.getId(), elder.getHomeAddress(), request.homePoint());
        }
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
                if (staffElderAssignments != null
                        && !staffElderAssignments.existsByStaff_IdAndElder_Id(staff.getId(), elder.getId())) {
                    long currentAssignedCount = staffs.findAll().stream()
                            .filter(s -> !s.getId().equals(staff.getId()))
                            .filter(s -> staffElderAssignments.extractElderIds(s).contains(elder.getId()))
                            .count();
                    if (currentAssignedCount >= 2) {
                        throw new ConflictException(
                                "Mỗi hộ gia đình chỉ được phân công tối đa 2 Staff giám sát.");
                    }
                    StaffElderAssignment assignment = new StaffElderAssignment();
                    assignment.setStaff(staff);
                    assignment.setElder(elder);
                    assignment.setAssignedByManager(manager);
                    assignment.setNote("Phân công từ hồ sơ Người cao tuổi");
                    staffElderAssignments.save(assignment);
                }
            }
        }
        if (request.profileStatus() != null) {
            elder.setProfileStatus(request.profileStatus());
        }
        return toResponse(repository.save(elder));
    }

    @Override
    @Transactional
    public ElderResponse addGuardian(CustomUserDetails actor, String elderId, ElderGuardianLinkRequest request) {
        requireGuardianManagementAccess(actor, elderId);
        Elder elder = repository.findById(elderId).orElseThrow(ResourceNotFoundException::new);
        String cleanPhone = request.phone().replaceAll("\\s+", "").trim();
        FamilyMember guardian = familyMembers.findByPhone(cleanPhone)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy tài khoản Người giám hộ với SĐT: " + cleanPhone));
        boolean alreadyLinked = resolveGuardianLinks(elder).stream()
                .anyMatch(g -> g.getFamilyMember() != null
                        && guardian.getId().equals(g.getFamilyMember().getId()));
        if (alreadyLinked) {
            throw new ConflictException("Tài khoản Người giám hộ này đã được liên kết với hồ sơ Người cao tuổi");
        }
        String rel = nonBlankOrDefault(request.relationship(), "Người giám hộ");
        boolean primary = resolveGuardianLinks(elder).isEmpty();
        elder.linkGuardian(guardian, rel, primary);
        return toResponse(repository.save(elder));
    }

    @Override
    @Transactional
    public ElderResponse removeGuardian(CustomUserDetails actor, String elderId, String guardianId) {
        requireGuardianManagementAccess(actor, elderId);
        Elder elder = repository.findById(elderId).orElseThrow(ResourceNotFoundException::new);
        List<ElderGuardian> links = new ArrayList<>(resolveGuardianLinks(elder));
        if (links.size() <= 1) {
            throw new BadRequestException("Hồ sơ Người cao tuổi phải có ít nhất 1 Người giám hộ");
        }
        ElderGuardian target = links.stream()
                .filter(g -> (g.getFamilyMember() != null && guardianId.equals(g.getFamilyMember().getId()))
                        || guardianId.equals(g.getId()))
                .findFirst()
                .orElseThrow(ResourceNotFoundException::new);
        boolean wasPrimary = target.isPrimary();
        elder.getGuardians().remove(target);
        if (wasPrimary && !elder.getGuardians().isEmpty()) {
            ElderGuardian nextPrimary = elder.getGuardians().get(0);
            nextPrimary.setIsPrimary(true);
            if (nextPrimary.getRelationshipWithElder() != null && !nextPrimary.getRelationshipWithElder().isBlank()) {
                elder.setRelationshipWithFamily(nextPrimary.getRelationshipWithElder());
            }
        }
        return toResponse(repository.save(elder));
    }

    private void requireGuardianManagementAccess(CustomUserDetails actor, String elderId) {
        if (actor == null) {
            throw new ForbiddenException();
        }
        if (actor.role() == UserRole.MANAGER) {
            return;
        }
        if (actor.role() == UserRole.FAMILY_MEMBER && repository.existsByIdAndGuardianId(elderId, actor.id())) {
            return;
        }
        throw new ForbiddenException();
    }

    private void linkAdditionalGuardiansByPhone(Elder elder, List<String> coGuardianPhones, String primaryPhone) {
        if (coGuardianPhones == null || coGuardianPhones.isEmpty()) {
            return;
        }
        for (String rawPhone : coGuardianPhones) {
            if (rawPhone == null || rawPhone.isBlank()) {
                continue;
            }
            String cleanPhone = rawPhone.replaceAll("\\s+", "").trim();
            if (primaryPhone != null && cleanPhone.equals(primaryPhone)) {
                continue;
            }
            FamilyMember coGuardian = familyMembers.findByPhone(cleanPhone)
                    .orElseThrow(() -> new BadRequestException(
                            "Không tìm thấy tài khoản Người giám hộ với SĐT: " + cleanPhone));
            boolean alreadyLinked = resolveGuardianLinks(elder).stream()
                    .anyMatch(g -> g.getFamilyMember() != null
                            && coGuardian.getId().equals(g.getFamilyMember().getId()));
            if (!alreadyLinked) {
                elder.linkGuardian(coGuardian, "Người giám hộ", false);
            }
        }
    }

    private void setPrimaryGuardian(Elder elder, FamilyMember target, String relationship) {
        String rel = nonBlankOrDefault(relationship, "Người giám hộ");
        boolean found = false;
        for (ElderGuardian link : elder.getGuardians()) {
            if (link.getFamilyMember() != null && target.getId().equals(link.getFamilyMember().getId())) {
                link.setIsPrimary(true);
                if (relationship != null && !relationship.isBlank()) {
                    link.setRelationshipWithElder(rel);
                }
                found = true;
            } else {
                link.setIsPrimary(false);
            }
        }
        if (!found) {
            elder.linkGuardian(target, rel, true);
        }
    }

    private void assignPhoneIfAbsent(Elder elder, String rawPhone) {
        if ((elder.getPhone() == null || elder.getPhone().isBlank())
                && rawPhone != null && !rawPhone.isBlank()) {
            assignUniqueElderPhone(elder, rawPhone);
        }
    }

    private void assignUniqueElderPhone(Elder elder, String rawPhone) {
        String cleanPhone = rawPhone.replaceAll("\\s+", "").trim();
        if (cleanPhone.isEmpty()) {
            elder.setPhone(null);
            return;
        }
        repository.findByPhone(cleanPhone)
                .filter(existing -> elder.getId() == null || !elder.getId().equals(existing.getId()))
                .ifPresent(existing -> {
                    throw new ConflictException("Số điện thoại người cao tuổi đã được đăng ký cho hồ sơ khác");
                });
        elder.setPhone(cleanPhone);
    }

    private String nonBlankOrDefault(String value, String fallback) {
        return value != null && !value.isBlank() ? value.trim() : fallback;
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
                        : "Người giám hộ");
        elder.setHomeAddress(request.homeAddress().trim());
        elder.setMedicalHistoryNotes(
                request.medicalHistoryNotes() != null && !request.medicalHistoryNotes().isBlank()
                        ? request.medicalHistoryNotes().trim()
                        : null);
        if (request.phone() != null) {
            assignUniqueElderPhone(elder, request.phone());
        }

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

    private List<ElderGuardian> resolveGuardianLinks(Elder entity) {
        List<ElderGuardian> direct = entity.getGuardians();
        if (direct != null && !direct.isEmpty()) {
            return direct.stream()
                    .sorted(Comparator.comparing(ElderGuardian::isPrimary).reversed())
                    .toList();
        }
        if (entity.getId() != null) {
            return elderGuardians.findByElder_IdOrderByIsPrimaryDescCreatedAtAsc(entity.getId());
        }
        return List.of();
    }

    private List<EmergencyContactResponse> resolveEmergencyContactsForResponse(
            Elder entity, List<ElderGuardian> guardianLinks) {
        List<EmergencyContactResponse> parsed = parseEmergencyContacts(entity.getEmergencyContacts());
        if (!parsed.isEmpty()) {
            return parsed;
        }
        List<EmergencyContactResponse> synthesized = new ArrayList<>();
        String localPhone = entity.getLocalEmergencyPhone();
        boolean matchedLocal = false;
        if (!guardianLinks.isEmpty()) {
            for (int i = 0; i < guardianLinks.size(); i++) {
                ElderGuardian link = guardianLinks.get(i);
                FamilyMember guardian = link.getFamilyMember();
                if (guardian == null) {
                    continue;
                }
                if (localPhone != null && localPhone.equals(guardian.getPhone())) {
                    matchedLocal = true;
                }
                String rel = link.getRelationshipWithElder() != null && !link.getRelationshipWithElder().isBlank()
                        ? link.getRelationshipWithElder()
                        : nonBlankOrDefault(entity.getRelationshipWithFamily(), "Người giám hộ");
                synthesized.add(new EmergencyContactResponse(
                        guardian.getFullName(),
                        rel,
                        guardian.getPhone(),
                        i == 0,
                        i == 0 ? "Tài khoản Người giám hộ chính" : "Tài khoản Người giám hộ liên kết"));
            }
            if (localPhone != null && !localPhone.isBlank() && !matchedLocal) {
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
        List<ElderGuardian> guardianLinks = resolveGuardianLinks(entity);
        FamilyMember family = !guardianLinks.isEmpty()
                ? guardianLinks.get(0).getFamilyMember()
                : entity.primaryGuardian();
        List<GuardianLinkResponse> guardianDtos = guardianLinks.stream()
                .filter(g -> g.getFamilyMember() != null)
                .map(g -> new GuardianLinkResponse(
                        g.getFamilyMember().getId(),
                        g.getFamilyMember().getFullName(),
                        g.getFamilyMember().getPhone(),
                        nonBlankOrDefault(g.getRelationshipWithElder(),
                                nonBlankOrDefault(entity.getRelationshipWithFamily(), "Người giám hộ")),
                        g.isPrimary()))
                .toList();
        Manager manager = entity.getManagedByManager();
        Staff staff = entity.getAssignedStaff();
        Smartwatch watch = smartwatches.findByElder_Id(entity.getId()).orElse(null);
        VitalRecord vital = vitalRecords.findFirstByElder_IdOrderByMeasuredAtDesc(entity.getId()).orElse(null);
        List<EmergencyContactResponse> contacts = resolveEmergencyContactsForResponse(entity, guardianLinks);
        String familyName = family != null ? family.getFullName() : null;
        String familyPhone = family != null ? family.getPhone() : null;
        String primaryContactName = !contacts.isEmpty() ? contacts.get(0).name() : familyName;
        String primaryContactPhone = !contacts.isEmpty()
                ? contacts.get(0).phone()
                : (familyPhone != null ? familyPhone : entity.getLocalEmergencyPhone());
        String relationship = entity.getRelationshipWithFamily();
        if ((relationship == null || relationship.isBlank()) && !guardianLinks.isEmpty()) {
            relationship = guardianLinks.get(0).getRelationshipWithElder();
        }
        return new ElderResponse(
                entity.getId(),
                entity.getFullName(),
                entity.getPhone(),
                entity.getDateOfBirth(),
                entity.getGender(),
                relationship,
                entity.getHomeAddress(),
                careLocations.read(CareLocationStore.HOME, entity.getId(), entity.getHomeAddress()),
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
                watch != null ? watch.getSerialNumber() : null,
                vital != null ? vital.getHeartRate() : null,
                vital != null ? vital.getSpo2() : null,
                watch != null ? watch.getBatteryPercent() : null,
                watch != null ? watch.getIsConnected() : null,
                entity.getCreatedAt(),
                contacts,
                guardianDtos);
    }
}
