package com.carenest.backend.repository;

import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.CaregiverDoc;
import com.carenest.backend.enums.CaregiverDocType;
import com.carenest.backend.enums.VerificationStatus;
import com.fasterxml.jackson.core.type.TypeReference;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class CaregiverDocRepository {
    private static final TypeReference<List<DocRecord>> LIST_TYPE = new TypeReference<>() {};

    private record DocRecord(
            String id,
            CaregiverDocType docType,
            String fileUrl,
            String fileContentBase64,
            String storageObjectKey,
            VerificationStatus verifyStatus,
            LocalDateTime uploadedAt) {}

    private final CaregiverRepository caregivers;

    public List<CaregiverDoc> findUploaded(String id, CaregiverDocType type, Pageable page) {
        Caregiver cg = caregivers.findById(id).orElse(null);
        if (cg == null) return List.of();
        List<CaregiverDoc> list = readDocs(cg).stream()
                .filter(r -> r.docType() == type
                        && (r.storageObjectKey() != null || r.fileContentBase64() != null))
                .map(r -> toEntity(r, cg))
                .sorted(Comparator.comparing(
                        (CaregiverDoc d) -> d.getUploadedAt() == null ? LocalDateTime.MIN : d.getUploadedAt()
                ).reversed().thenComparing(d -> d.getId() == null ? "" : d.getId(), Comparator.reverseOrder()))
                .toList();
        return JsonPayloadCodec.toPage(list, page).getContent();
    }

    public List<CaregiverDocType> uploadedTypes(String id) {
        Caregiver cg = caregivers.findById(id).orElse(null);
        if (cg == null) return List.of();
        return readDocs(cg).stream()
                .filter(r -> r.storageObjectKey() != null || r.fileContentBase64() != null)
                .map(DocRecord::docType)
                .distinct()
                .toList();
    }

    public Page<CaregiverDoc> findByCaregiver_Id(String id, Pageable page) {
        Caregiver cg = caregivers.findById(id).orElse(null);
        if (cg == null) return JsonPayloadCodec.toPage(List.of(), page);
        List<CaregiverDoc> list = readDocs(cg).stream().map(r -> toEntity(r, cg)).toList();
        return JsonPayloadCodec.toPage(list, page);
    }

    public Optional<CaregiverDoc> findById(String id) {
        if (id == null) return Optional.empty();
        for (Caregiver cg : caregivers.findAll()) {
            for (DocRecord r : readDocs(cg)) {
                if (id.equals(r.id())) {
                    return Optional.of(toEntity(r, cg));
                }
            }
        }
        return Optional.empty();
    }

    public CaregiverDoc save(CaregiverDoc entity) {
        if (entity.getId() == null || entity.getId().isBlank()) {
            entity.setId(UUID.randomUUID().toString());
        }
        if (entity.getUploadedAt() == null) {
            entity.setUploadedAt(LocalDateTime.now());
        }
        Caregiver cg = entity.getCaregiver() != null && entity.getCaregiver().getId() != null
                ? caregivers.findById(entity.getCaregiver().getId()).orElse(entity.getCaregiver())
                : null;
        if (cg != null) {
            List<DocRecord> list = new ArrayList<>(readDocs(cg));
            list.removeIf(r -> entity.getId().equals(r.id()));
            list.add(toRecord(entity));
            cg.setDocumentsJson(JsonPayloadCodec.toJson(list));
            caregivers.save(cg);
        }
        return entity;
    }

    public void delete(CaregiverDoc entity) {
        if (entity == null || entity.getId() == null || entity.getCaregiver() == null) return;
        caregivers.findById(entity.getCaregiver().getId()).ifPresent(cg -> {
            List<DocRecord> list = new ArrayList<>(readDocs(cg));
            if (list.removeIf(r -> entity.getId().equals(r.id()))) {
                cg.setDocumentsJson(JsonPayloadCodec.toJson(list));
                caregivers.save(cg);
            }
        });
    }

    private List<DocRecord> readDocs(Caregiver cg) {
        String json = cg.getDocumentsJson();
        if (json == null || json.isBlank()) return List.of();
        try {
            List<DocRecord> list = JsonPayloadCodec.mapper().readValue(json, LIST_TYPE);
            return list == null ? List.of() : list;
        } catch (Exception ex) {
            return List.of();
        }
    }

    private static DocRecord toRecord(CaregiverDoc d) {
        String b64 = d.getFileContent() != null ? Base64.getEncoder().encodeToString(d.getFileContent()) : null;
        return new DocRecord(d.getId(), d.getDocType(), d.getFileUrl(), b64,
                d.getStorageObjectKey(), d.getVerifyStatus(), d.getUploadedAt());
    }

    private static CaregiverDoc toEntity(DocRecord r, Caregiver cg) {
        CaregiverDoc d = new CaregiverDoc();
        d.setId(r.id());
        d.setCaregiver(cg);
        d.setDocType(r.docType());
        d.setFileUrl(r.fileUrl());
        if (r.fileContentBase64() != null) {
            d.setFileContent(Base64.getDecoder().decode(r.fileContentBase64()));
        }
        d.setStorageObjectKey(r.storageObjectKey());
        d.setVerifyStatus(r.verifyStatus());
        d.setUploadedAt(r.uploadedAt());
        return d;
    }
}
