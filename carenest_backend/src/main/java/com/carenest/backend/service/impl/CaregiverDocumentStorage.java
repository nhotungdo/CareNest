package com.carenest.backend.service.impl;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Kết nối fake-gcs-server (mặc định http://localhost:4443) cho bucket 4 loại tài liệu Người chăm sóc
 * ({@code carenest-caregiver-docs-local}).
 */
@Service
public class CaregiverDocumentStorage {
    private final FakeGcsBucketClient client;

    public CaregiverDocumentStorage(
            @Value("${carenest.storage.gcs.endpoint:http://localhost:4443}") String endpoint,
            @Value("${carenest.storage.gcs.project-id:carenest-local}") String projectId,
            @Value("${carenest.storage.gcs.caregiver-bucket:carenest-caregiver-docs-local}") String bucketName) {
        this.client = new FakeGcsBucketClient(endpoint, projectId, bucketName, "carenest-caregiver-docs-local");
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
