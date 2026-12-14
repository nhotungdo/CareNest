package com.carenest.backend.service;

import com.carenest.backend.dto.response.ElderMedicalRecordResponse;
import com.carenest.backend.dto.response.LatestMedicalSheetMetricsResponse;
import com.carenest.backend.entity.ElderMedicalAttachment;
import com.carenest.backend.security.CustomUserDetails;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

public interface ElderMedicalRecordService {
    record DownloadedAttachment(ElderMedicalAttachment metadata, byte[] bytes) {
    }

    List<ElderMedicalRecordResponse> list(CustomUserDetails actor, String elderId);

    default ElderMedicalRecordResponse create(
            CustomUserDetails actor,
            String elderId,
            String title,
            MultipartFile file) {
        return create(actor, elderId, title, file, null);
    }

    ElderMedicalRecordResponse create(
            CustomUserDetails actor,
            String elderId,
            String title,
            MultipartFile file,
            String conflictAction);

    DownloadedAttachment download(CustomUserDetails actor, String elderId, String recordId);

    DownloadedAttachment downloadById(CustomUserDetails actor, String recordId);

    DownloadedAttachment downloadSheet(CustomUserDetails actor, String elderId, String recordId);

    LatestMedicalSheetMetricsResponse getLatestSheetMetrics(CustomUserDetails actor, String elderId);

    void delete(CustomUserDetails actor, String elderId, String recordId);
}
