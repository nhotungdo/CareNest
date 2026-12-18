package com.carenest.backend.service.impl;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Kết nối fake-gcs-server (mặc định http://localhost:4443) cho bucket lưu trữ
 * bảng tính (sheet .xlsx) các feedback trước khi xóa khỏi database.
 */
@Service
public class FeedbackArchiveStorage {
    private final FakeGcsBucketClient client;

    public FeedbackArchiveStorage(
            @Value("${carenest.storage.gcs.endpoint:http://localhost:4443}") String endpoint,
            @Value("${carenest.storage.gcs.project-id:carenest-local}") String projectId,
            @Value("${carenest.storage.gcs.feedback-archive-bucket:carenest-feedback-archive-local}") String bucketName) {
        this.client = new FakeGcsBucketClient(endpoint, projectId, bucketName, "carenest-feedback-archive-local");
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
