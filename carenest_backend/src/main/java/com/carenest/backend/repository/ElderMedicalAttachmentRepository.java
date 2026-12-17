package com.carenest.backend.repository;

import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.ElderMedicalAttachment;
import com.fasterxml.jackson.core.type.TypeReference;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ElderMedicalAttachmentRepository {
    private static final TypeReference<List<AttachmentRecord>> LIST_TYPE = new TypeReference<>() {};

    private record AttachmentRecord(
            String id,
            String storageObjectKey,
            String originalFileName,
            String contentType,
            long fileSize,
            String sheetObjectKey,
            Double extractedSpo2,
            Integer extractedHeartRate,
            Integer extractedPulse,
            String extractedInfoSummary,
            String uploadedById,
            String uploadedByRole,
            String uploadedByName,
            LocalDateTime uploadedAt) {}

    private final ElderRepository elders;

    public List<ElderMedicalAttachment> findByElder_IdOrderByUploadedAtDesc(String elderId) {
        Elder elder = elders.findById(elderId).orElse(null);
        if (elder == null) return List.of();
        return readRecords(elder).stream()
                .map(r -> toEntity(r, elder))
                .sorted(Comparator.comparing(
                        (ElderMedicalAttachment a) -> a.getUploadedAt() == null ? LocalDateTime.MIN : a.getUploadedAt()
                ).reversed())
                .toList();
    }

    public Optional<ElderMedicalAttachment> findByIdAndElder_Id(String id, String elderId) {
        return findByElder_IdOrderByUploadedAtDesc(elderId).stream()
                .filter(a -> id != null && id.equals(a.getId()))
                .findFirst();
    }

    public Optional<ElderMedicalAttachment> findById(String id) {
        if (id == null) return Optional.empty();
        for (Elder elder : elders.findAll()) {
            for (AttachmentRecord r : readRecords(elder)) {
                if (id.equals(r.id())) {
                    return Optional.of(toEntity(r, elder));
                }
            }
        }
        return Optional.empty();
    }

    public ElderMedicalAttachment save(ElderMedicalAttachment entity) {
        if (entity.getId() == null || entity.getId().isBlank()) {
            entity.setId(UUID.randomUUID().toString());
        }
        if (entity.getUploadedAt() == null) {
            entity.setUploadedAt(LocalDateTime.now());
        }
        Elder elder = entity.getElder() != null && entity.getElder().getId() != null
                ? elders.findById(entity.getElder().getId()).orElse(entity.getElder())
                : null;
        if (elder != null) {
            List<AttachmentRecord> list = new ArrayList<>(readRecords(elder));
            list.removeIf(r -> entity.getId().equals(r.id()));
            list.add(toRecord(entity));
            elder.setMedicalAttachmentsJson(JsonPayloadCodec.toJson(list));
            elders.save(elder);
        }
        return entity;
    }

    public void delete(ElderMedicalAttachment entity) {
        if (entity == null || entity.getId() == null || entity.getElder() == null) return;
        elders.findById(entity.getElder().getId()).ifPresent(elder -> {
            List<AttachmentRecord> list = new ArrayList<>(readRecords(elder));
            if (list.removeIf(r -> entity.getId().equals(r.id()))) {
                elder.setMedicalAttachmentsJson(JsonPayloadCodec.toJson(list));
                elders.save(elder);
            }
        });
    }

    private List<AttachmentRecord> readRecords(Elder elder) {
        String json = elder.getMedicalAttachmentsJson();
        if (json == null || json.isBlank()) return List.of();
        try {
            List<AttachmentRecord> list = JsonPayloadCodec.mapper().readValue(json, LIST_TYPE);
            return list == null ? List.of() : list;
        } catch (Exception ex) {
            return List.of();
        }
    }

    private static AttachmentRecord toRecord(ElderMedicalAttachment a) {
        return new AttachmentRecord(
                a.getId(), a.getStorageObjectKey(), a.getOriginalFileName(), a.getContentType(),
                a.getFileSize(), a.getSheetObjectKey(), a.getExtractedSpo2(), a.getExtractedHeartRate(),
                a.getExtractedPulse(), a.getExtractedInfoSummary(), a.getUploadedById(),
                a.getUploadedByRole(), a.getUploadedByName(), a.getUploadedAt());
    }

    private static ElderMedicalAttachment toEntity(AttachmentRecord r, Elder elder) {
        ElderMedicalAttachment a = new ElderMedicalAttachment();
        a.setId(r.id());
        a.setElder(elder);
        a.setStorageObjectKey(r.storageObjectKey());
        a.setOriginalFileName(r.originalFileName());
        a.setContentType(r.contentType());
        a.setFileSize(r.fileSize());
        a.setSheetObjectKey(r.sheetObjectKey());
        a.setExtractedSpo2(r.extractedSpo2());
        a.setExtractedHeartRate(r.extractedHeartRate());
        a.setExtractedPulse(r.extractedPulse());
        a.setExtractedInfoSummary(r.extractedInfoSummary());
        a.setUploadedById(r.uploadedById());
        a.setUploadedByRole(r.uploadedByRole());
        a.setUploadedByName(r.uploadedByName());
        a.setUploadedAt(r.uploadedAt());
        return a;
    }
}
