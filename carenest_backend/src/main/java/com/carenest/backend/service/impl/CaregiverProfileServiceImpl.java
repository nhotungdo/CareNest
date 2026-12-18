package com.carenest.backend.service.impl;

import com.carenest.backend.dto.LocationPoint;
import com.carenest.backend.dto.request.CaregiverProfileRequest;
import com.carenest.backend.dto.request.CaregiverWorkAreaRequest;
import com.carenest.backend.dto.request.CaregiverReviewRequest;
import com.carenest.backend.dto.response.CaregiverProfileResponse;
import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.CaregiverDoc;
import com.carenest.backend.enums.*;
import com.carenest.backend.exception.*;
import com.carenest.backend.repository.*;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CaregiverProfileService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CaregiverProfileServiceImpl implements CaregiverProfileService {
    private static final int MAX_BYTES = 10 * 1024 * 1024;

    private final CaregiverRepository caregivers;
    private final CaregiverDocRepository documents;
    private final ManagerRepository managers;
    private final ObjectMapper mapper;
    private final CaregiverDocumentStorage storage;
    private final CareLocationStore careLocations;

    @Override
    public org.springframework.data.domain.Page<CaregiverProfileResponse> pending(
            CustomUserDetails actor, org.springframework.data.domain.Pageable page) {
        if (actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }
        return caregivers.findByRecruitmentStatusAndSubmittedAtIsNotNull(RecruitmentStatus.PENDING, page)
                .map(this::response);
    }

    @Override
    public CaregiverProfileResponse read(CustomUserDetails actor, String id) {
        return response(readable(actor, id));
    }

    @Override
    @Transactional
    public CaregiverProfileResponse save(CustomUserDetails actor, CaregiverProfileRequest request) {
        Caregiver caregiver = lockOwn(actor);
        requireEditable(caregiver);
        applyProfile(caregiver, request);
        return response(caregiver);
    }

    private void applyProfile(Caregiver caregiver, CaregiverProfileRequest request) {
        caregiver.setFullName(request.fullName().trim());
        caregiver.setPersonalBio(request.personalBio());
        caregiver.setExperienceYears(request.experienceYears());
        caregiver.setSkills(mapper.valueToTree(request.skills().stream().map(String::trim).distinct().toList()));
        if (request.specialtyGroups() != null) {
            caregiver.setSpecialtyGroups(mapper.valueToTree(request.specialtyGroups().stream().distinct().toList()));
        }
        if (request.desiredJobs() != null) {
            caregiver.setDesiredJobs(mapper.valueToTree(request.desiredJobs().stream().distinct().toList()));
        }
        if (request.preferredWorkArea() != null) {
            String area = request.preferredWorkArea().strip();
            updateArea(caregiver, area.isEmpty() ? null : area);
        }
        if (request.workAddressDetail() != null || request.workPoint() != null) {
            saveWorkLocation(caregiver, request.workAddressDetail(), request.workPoint());
        }
    }

    private void saveWorkLocation(Caregiver caregiver, String detail, LocationPoint point) {
        var area = caregiver.getPreferredWorkArea();
        if (area == null || detail == null || detail.isBlank() || point == null) {
            throw new BadRequestException("Nhập địa chỉ chi tiết và xác nhận vị trí trên bản đồ.");
        }
        String address = detail.strip() + ", " + area;
        if (address.length() > 255) {
            throw new BadRequestException("Địa chỉ nhận việc quá dài.");
        }
        careLocations.save(CareLocationStore.CAREGIVER_WORK, caregiver.getId(), address, point);
        caregiver.setRegistrationWorkAddress(address);
    }

    @Override
    @Transactional
    public CaregiverProfileResponse upload(CustomUserDetails actor, CaregiverDocType type, MultipartFile file) {
        Caregiver caregiver = lockOwn(actor);
        requireEditable(caregiver);
        byte[] bytes = validFile(file);
        CaregiverDoc doc = uploadedDocument(caregiver.getId(), type).orElseGet(CaregiverDoc::new);
        String previousKey = doc.getStorageObjectKey();
        String objectKey = "caregivers/" + caregiver.getId() + "/" + type + "/" + UUID.randomUUID();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        storage.deleteIfPresent(objectKey);
                    } else if (status == STATUS_COMMITTED && previousKey != null) {
                        storage.deleteIfPresent(previousKey);
                    }
                }
            });
        }
        storage.upload(objectKey, bytes);
        doc.setCaregiver(caregiver);
        doc.setDocType(type);
        doc.setVerifyStatus(VerificationStatus.PENDING);
        doc.setFileUrl("/api/v1/caregiver-profiles/" + caregiver.getId() + "/documents/" + type);
        doc.setStorageObjectKey(objectKey);
        doc.setFileContent(null);
        documents.save(doc);
        return response(caregiver);
    }

    @Override
    @Transactional
    public CaregiverProfileResponse updateWorkArea(CustomUserDetails actor, CaregiverWorkAreaRequest request) {
        Caregiver caregiver = lockOwn(actor);
        if (caregiver.getRecruitmentStatus() != RecruitmentStatus.APPROVED) {
            throw new ConflictException();
        }
        String area = requireWorkArea(request.preferredWorkArea());
        updateArea(caregiver, area);
        if (request.workAddressDetail() != null || request.workPoint() != null) {
            saveWorkLocation(caregiver, request.workAddressDetail(), request.workPoint());
        } else if (caregiver.getRegistrationWorkAddress() == null) {
            caregiver.setRegistrationWorkAddress(area);
        }
        return response(caregiver);
    }

    private void updateArea(Caregiver caregiver, String area) {
        if (!Objects.equals(caregiver.getPreferredWorkArea(), area)) {
            caregiver.setRegistrationWorkAddress(area);
        }
        caregiver.setPreferredWorkArea(area);
    }

    @Override
    @Transactional
    public CaregiverProfileResponse submit(CustomUserDetails actor, CaregiverProfileRequest request) {
        Caregiver caregiver = lockOwn(actor);
        if (caregiver.getSubmittedAt() != null && caregiver.getRecruitmentStatus() == RecruitmentStatus.PENDING) {
            return response(caregiver);
        }
        requireEditable(caregiver);
        String area = requireWorkArea(request == null ? caregiver.getPreferredWorkArea() : request.preferredWorkArea());
        if (request != null) {
            applyProfile(caregiver, request);
        }
        var skills = caregiver.getSkills();
        if (caregiver.getExperienceYears() == null || skills == null || !skills.isArray() || skills.isEmpty()
                || documents.uploadedTypes(caregiver.getId()).size() != CaregiverDocType.values().length) {
            throw new BadRequestException("Complete your experience, skills and all four documents before submitting.");
        }
        caregiver.setPreferredWorkArea(area);
        if (caregiver.getRegistrationWorkAddress() == null) {
            caregiver.setRegistrationWorkAddress(area);
        }
        caregiver.setSubmittedAt(LocalDateTime.now().truncatedTo(ChronoUnit.MICROS));
        caregiver.setRecruitmentStatus(RecruitmentStatus.PENDING);
        caregiver.setReviewedAt(null);
        return response(caregiver);
    }

    @Override
    @Transactional
    public CaregiverProfileResponse review(CustomUserDetails actor, String id, CaregiverReviewRequest request) {
        if (actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }
        var decision = request.decision();
        if (decision == RecruitmentStatus.PENDING) {
            throw new BadRequestException("Select Approve or Reject.");
        }
        String reason = request.reason() == null ? null : request.reason().strip();
        if (decision == RecruitmentStatus.REJECTED && (reason == null || reason.isEmpty())) {
            throw new BadRequestException("Enter a rejection reason.");
        }
        Caregiver caregiver = caregivers.findForUpdate(id).orElseThrow(ResourceNotFoundException::new);
        if (caregiver.getRecruitmentStatus() != RecruitmentStatus.PENDING
                || caregiver.getSubmittedAt() == null
                || !caregiver.getSubmittedAt().equals(request.submittedAt())) {
            throw new ConflictException();
        }
        caregiver.setRecruitmentStatus(decision);
        caregiver.setReviewedAt(LocalDateTime.now().truncatedTo(ChronoUnit.MICROS));
        if (decision == RecruitmentStatus.APPROVED) {
            caregiver.setApprovedByManager(managers.getReferenceById(actor.id()));
            caregiver.setRejectionReason(null);
        } else {
            caregiver.setRejectionReason(reason);
        }
        return response(caregiver);
    }

    @Override
    public byte[] download(CustomUserDetails actor, String id, CaregiverDocType type) {
        readable(actor, id);
        CaregiverDoc doc = uploadedDocument(id, type).orElseThrow(ResourceNotFoundException::new);
        String objectKey = doc.getStorageObjectKey();
        return objectKey == null ? doc.getFileContent() : storage.download(objectKey);
    }

    private Optional<CaregiverDoc> uploadedDocument(String id, CaregiverDocType type) {
        return documents.findUploaded(id, type, PageRequest.of(0, 1)).stream().findFirst();
    }

    private Caregiver readable(CustomUserDetails actor, String id) {
        boolean owner = actor.role() == UserRole.CAREGIVER && actor.id().equals(id);
        if (!owner && actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }
        Caregiver caregiver = caregivers.findById(id).orElseThrow(ResourceNotFoundException::new);
        if (!owner && caregiver.getSubmittedAt() == null) {
            throw new ResourceNotFoundException();
        }
        return caregiver;
    }

    private Caregiver lockOwn(CustomUserDetails actor) {
        if (actor.role() != UserRole.CAREGIVER) {
            throw new ForbiddenException();
        }
        return caregivers.findForUpdate(actor.id()).orElseThrow(ResourceNotFoundException::new);
    }

    private String requireWorkArea(String workArea) {
        String[] areaParts = workArea == null ? new String[0] : workArea.split(",", -1);
        if (areaParts.length != 2 || areaParts[0].isBlank() || areaParts[1].isBlank()) {
            throw new BadRequestException("Chọn đủ tỉnh/thành phố và phường/xã muốn nhận việc.");
        }
        String area = areaParts[0].strip() + ", " + areaParts[1].strip();
        if (area.length() > 255) {
            throw new BadRequestException("Work area must be at most 255 characters.");
        }
        return area;
    }

    private void requireEditable(Caregiver caregiver) {
        if (caregiver.getRecruitmentStatus() == RecruitmentStatus.REJECTED) {
            return;
        }
        if (caregiver.getSubmittedAt() != null || caregiver.getRecruitmentStatus() != RecruitmentStatus.PENDING) {
            throw new ConflictException();
        }
    }

    private CaregiverProfileResponse response(Caregiver caregiver) {
        var address = caregiver.getRegistrationWorkAddress();
        var point = careLocations.read(CareLocationStore.CAREGIVER_WORK, caregiver.getId(), address);
        var areaSuffix = ", " + caregiver.getPreferredWorkArea();
        var detail = point != null && address.endsWith(areaSuffix)
                ? address.substring(0, address.length() - areaSuffix.length()) : null;
        return new CaregiverProfileResponse(caregiver.getId(), caregiver.getFullName(), caregiver.getPersonalBio(),
                caregiver.getExperienceYears(), caregiver.getSkills(),
                caregiver.getDesiredJobs() == null ? mapper.createArrayNode() : caregiver.getDesiredJobs(),
                caregiver.getRecruitmentStatus(),
                caregiver.getSubmittedAt(), caregiver.getReviewedAt(), caregiver.getRejectionReason(),
                documents.uploadedTypes(caregiver.getId()), caregiver.getPhone(), caregiver.getPreferredWorkArea(),
                caregiver.getSpecialtyGroups() == null ? mapper.createArrayNode() : caregiver.getSpecialtyGroups(),
                detail, detail == null ? null : point);
    }

    private byte[] validFile(MultipartFile file) {
        if (file.isEmpty() || file.getSize() > MAX_BYTES) {
            throw new BadRequestException("Upload a PDF, JPEG or PNG of at most 10 MB.");
        }
        try {
            byte[] bytes = file.getBytes();
            if (startsWith(bytes, 0x25, 0x50, 0x44, 0x46, 0x2d)
                    || startsWith(bytes, 0xff, 0xd8, 0xff)
                    || startsWith(bytes, 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)) {
                return bytes;
            }
        } catch (IOException e) {
            throw new BadRequestException("The uploaded file could not be read.");
        }
        throw new BadRequestException("Upload a PDF, JPEG or PNG of at most 10 MB.");
    }

    private boolean startsWith(byte[] bytes, int... signature) {
        if (bytes.length < signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if (Byte.toUnsignedInt(bytes[i]) != signature[i]) {
                return false;
            }
        }
        return true;
    }
}
