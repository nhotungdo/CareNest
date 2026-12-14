package com.carenest.backend.service;

import com.carenest.backend.dto.response.ElderMedicalRecordResponse;
import com.carenest.backend.entity.ElderMedicalAttachment;
import com.carenest.backend.security.CustomUserDetails;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

public interface ElderMedicalRecordService {
    record DownloadedAttachment(ElderMedicalAttachment metadata, byte[] bytes) {
    }

    List<ElderMedicalRecordResponse> list(CustomUserDetails actor, String elderId);

    ElderMedicalRecordResponse create(
            CustomUserDetails actor,
            String elderId,
            String title,
            MultipartFile file);

    DownloadedAttachment download(CustomUserDetails actor, String elderId, String recordId);

    DownloadedAttachment downloadById(CustomUserDetails actor, String recordId);

    DownloadedAttachment downloadSheet(CustomUserDetails actor, String elderId, String recordId);

    void delete(CustomUserDetails actor, String elderId, String recordId);
}
