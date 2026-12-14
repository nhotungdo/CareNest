package com.carenest.backend.service.impl;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Kết nối fake-gcs-server (mặc định http://localhost:4443) cho bucket hồ sơ bệnh lý Người cao tuổi.
 */
@Service
public class ElderMedicalDocumentStorage {
    private final FakeGcsBucketClient client;

    public ElderMedicalDocumentStorage(
            @Value("${carenest.storage.gcs.endpoint:http://localhost:4443}") String endpoint,
            @Value("${carenest.storage.gcs.project-id:carenest-local}") String projectId,
            @Value("${carenest.storage.gcs.elder-medical-bucket:carenest-elder-medical-local}") String bucketName) {
        this.client = new FakeGcsBucketClient(endpoint, projectId, bucketName, "carenest-elder-medical-local");
    }

    public String bucketName() {
        return client.bucketName();
    }

    public String store(String objectKey, String contentType, byte[] bytes) {
        return client.store(objectKey, contentType, bytes);
    }

    public byte[] download(String objectKey) {
        return client.download(objectKey);
    }

    public void delete(String objectKey) {
        client.delete(objectKey);
    }
}
