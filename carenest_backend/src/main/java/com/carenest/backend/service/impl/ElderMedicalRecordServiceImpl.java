package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.ElderMedicalRecordResponse;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.ElderMedicalAttachment;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.ElderMedicalAttachmentRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.ElderMedicalRecordService;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ElderMedicalRecordServiceImpl implements ElderMedicalRecordService {
    private static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "application/pdf",
            "image/jpeg",
            "image/jpg",
            "image/png");

    private final ElderMedicalAttachmentRepository repository;
    private final ElderRepository elders;
    private final UserDataAccess access;
    private final ElderMedicalDocumentStorage storage;
    private final MedicalRecordParserService parserService;
    private final MedicalSheetExportService sheetExportService;

    @Override
    public List<ElderMedicalRecordResponse> list(CustomUserDetails actor, String elderId) {
        requireReadAccess(actor, elderId);
        return repository.findByElder_IdOrderByUploadedAtDesc(elderId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public ElderMedicalRecordResponse create(
            CustomUserDetails actor,
            String elderId,
            String title,
            MultipartFile file) {
        requireWriteAccess(actor, elderId);
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Vui lòng chọn tệp hồ sơ bệnh án để tải lên");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new BadRequestException("Tệp đính kèm vượt quá giới hạn 10 MB");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new BadRequestException("Không thể đọc nội dung tệp đính kèm");
        }

        String rawFileName = file.getOriginalFilename();
        String originalFileName = (rawFileName != null && !rawFileName.isBlank())
                ? rawFileName.trim()
                : ((title != null && !title.isBlank()) ? title.trim() : "medical-record.pdf");
        if (originalFileName.length() > 255) {
            originalFileName = originalFileName.substring(0, 255);
        }

        String contentType = resolveContentType(file.getContentType(), originalFileName, bytes);
        Elder elder = elders.findById(elderId).orElseThrow(ResourceNotFoundException::new);

        String fileUuid = UUID.randomUUID().toString();
        String objectKey = "elders/" + elderId + "/medical-records/" + fileUuid;
        storage.store(objectKey, contentType, bytes);

        LocalDateTime now = LocalDateTime.now();
        MedicalRecordParserService.ParsedMedicalData parsed = parserService.parse(bytes, contentType);
        String sheetObjectKey = "elders/" + elderId + "/medical-sheets/" + fileUuid + ".xlsx";
        byte[] sheetBytes = sheetExportService.buildMedicalSheetXlsx(
                fileUuid, elderId, originalFileName, now, parsed);
        storage.store(sheetObjectKey, MedicalSheetExportService.XLSX_CONTENT_TYPE, sheetBytes);

        ElderMedicalAttachment attachment = new ElderMedicalAttachment();
        attachment.setElder(elder);
        attachment.setStorageObjectKey(objectKey);
        attachment.setOriginalFileName(originalFileName);
        attachment.setContentType(contentType);
        attachment.setFileSize(bytes.length);
        attachment.setSheetObjectKey(sheetObjectKey);
        attachment.setExtractedSpo2(parsed.spo2());
        attachment.setExtractedHeartRate(parsed.heartRate());
        attachment.setExtractedPulse(parsed.pulse());
        attachment.setExtractedInfoSummary(parsed.extractedSummary());
        attachment.setUploadedById(actor.id());
        attachment.setUploadedByRole(actor.role() != null ? actor.role().name() : null);
        attachment.setUploadedByName(actor.fullName() != null && !actor.fullName().isBlank()
                ? actor.fullName()
                : actor.getUsername());
        attachment.setUploadedAt(now);

        return toResponse(repository.save(attachment));
    }

    @Override
    public DownloadedAttachment download(CustomUserDetails actor, String elderId, String recordId) {
        requireReadAccess(actor, elderId);
        ElderMedicalAttachment attachment = repository.findById(recordId)
                .orElseThrow(ResourceNotFoundException::new);
        if (!elderId.equals(attachment.getElder().getId())) {
            throw new ForbiddenException();
        }
        byte[] bytes = storage.download(attachment.getStorageObjectKey());
        return new DownloadedAttachment(attachment, bytes);
    }

    @Override
    public DownloadedAttachment downloadById(CustomUserDetails actor, String recordId) {
        ElderMedicalAttachment attachment = repository.findById(recordId)
                .orElseThrow(ResourceNotFoundException::new);
        requireReadAccess(actor, attachment.getElder().getId());
        byte[] bytes = storage.download(attachment.getStorageObjectKey());
        return new DownloadedAttachment(attachment, bytes);
    }

    @Override
    public DownloadedAttachment downloadSheet(CustomUserDetails actor, String elderId, String recordId) {
        requireReadAccess(actor, elderId);
        ElderMedicalAttachment attachment = repository.findById(recordId)
                .orElseThrow(ResourceNotFoundException::new);
        if (!elderId.equals(attachment.getElder().getId())) {
            throw new ForbiddenException();
        }
        if (attachment.getSheetObjectKey() == null || attachment.getSheetObjectKey().isBlank()) {
            throw new ResourceNotFoundException("Chưa có file sheet trích xuất cho hồ sơ này");
        }
        byte[] bytes = storage.download(attachment.getSheetObjectKey());
        return new DownloadedAttachment(attachment, bytes);
    }

    @Override
    @Transactional
    public void delete(CustomUserDetails actor, String elderId, String recordId) {
        requireWriteAccess(actor, elderId);
        ElderMedicalAttachment attachment = repository.findById(recordId)
                .orElseThrow(ResourceNotFoundException::new);
        if (!elderId.equals(attachment.getElder().getId())) {
            throw new ForbiddenException();
        }
        storage.delete(attachment.getStorageObjectKey());
        storage.delete(attachment.getSheetObjectKey());
        repository.delete(attachment);
    }

    private void requireReadAccess(CustomUserDetails actor, String elderId) {
        if (actor == null) {
            throw new ForbiddenException();
        }
        if (actor.role() == UserRole.MANAGER) {
            if (!elders.existsById(elderId)) {
                throw new ResourceNotFoundException();
            }
            return;
        }
        access.requireElderAccess(actor, elderId);
    }

    private void requireWriteAccess(CustomUserDetails actor, String elderId) {
        if (actor == null) {
            throw new ForbiddenException();
        }
        if (actor.role() == UserRole.MANAGER) {
            if (!elders.existsById(elderId)) {
                throw new ResourceNotFoundException();
            }
            return;
        }
        if (actor.role() == UserRole.FAMILY_MEMBER
                && elders.existsByIdAndFamilyMember_Id(elderId, actor.id())) {
            return;
        }
        throw new ForbiddenException();
    }

    private String resolveContentType(String rawContentType, String fileName, byte[] bytes) {
        if (rawContentType != null && ALLOWED_CONTENT_TYPES.contains(rawContentType.trim().toLowerCase())) {
            return rawContentType.trim().toLowerCase();
        }
        if (bytes.length >= 4 && bytes[0] == 0x25 && bytes[1] == 0x50 && bytes[2] == 0x44 && bytes[3] == 0x46) {
            return "application/pdf";
        }
        String lower = fileName.toLowerCase();
        if (lower.endsWith(".pdf")) return "application/pdf";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".png")) return "image/png";
        throw new BadRequestException("Chỉ hỗ trợ tệp PDF, JPG hoặc PNG (tối đa 10 MB)");
    }

    private ElderMedicalRecordResponse toResponse(ElderMedicalAttachment a) {
        return new ElderMedicalRecordResponse(
                a.getId(),
                a.getElder().getId(),
                a.getStorageObjectKey(),
                a.getOriginalFileName(),
                a.getOriginalFileName(),
                a.getContentType(),
                a.getFileSize(),
                a.getUploadedById(),
                a.getUploadedByRole(),
                a.getUploadedByName(),
                a.getUploadedAt(),
                a.getOriginalFileName(),
                true,
                a.getUploadedAt(),
                a.getSheetObjectKey(),
                a.getExtractedSpo2(),
                a.getExtractedHeartRate(),
                a.getExtractedPulse(),
                a.getExtractedInfoSummary());
    }
}
