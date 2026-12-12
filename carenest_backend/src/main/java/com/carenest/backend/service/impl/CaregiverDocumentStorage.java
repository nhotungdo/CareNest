package com.carenest.backend.service.impl;

import com.carenest.backend.exception.ResourceNotFoundException;
import com.google.cloud.NoCredentials;
import com.google.cloud.storage.BlobId;
import com.google.cloud.storage.BlobInfo;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageException;
import com.google.cloud.storage.StorageOptions;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.function.SingletonSupplier;

@Component
@Slf4j
public class CaregiverDocumentStorage {
    private final String bucket;
    private final SingletonSupplier<Storage> client;

    public CaregiverDocumentStorage(@Value("${carenest.storage.caregiver-documents.bucket}") String bucket,
            @Value("${carenest.storage.caregiver-documents.emulator-url}") String emulatorUrl) {
        this.bucket = bucket;
        this.client = SingletonSupplier.of(() -> {
            if (emulatorUrl.isBlank()) {
                return StorageOptions.getDefaultInstance().getService();
            }
            return StorageOptions.newBuilder()
                    .setHost(emulatorUrl)
                    .setProjectId("carenest-local")
                    .setCredentials(NoCredentials.getInstance())
                    .build()
                    .getService();
        });
    }

    public void upload(String objectKey, byte[] content) {
        BlobInfo object = BlobInfo.newBuilder(BlobId.of(bucketName(), objectKey))
                .setContentType("application/octet-stream")
                .setCacheControl("private, no-store")
                .build();
        client.obtain().create(object, content, Storage.BlobTargetOption.doesNotExist());
    }

    public byte[] download(String objectKey) {
        try {
            return client.obtain().readAllBytes(BlobId.of(bucketName(), objectKey));
        } catch (StorageException e) {
            if (e.getCode() == 404) {
                throw new ResourceNotFoundException();
            }
            throw e;
        }
    }

    public void deleteIfPresent(String objectKey) {
        try {
            client.obtain().delete(BlobId.of(bucketName(), objectKey));
        } catch (RuntimeException e) {
            log.warn("Could not remove caregiver document object {}", objectKey, e);
        }
    }

    private String bucketName() {
        if (bucket.isBlank()) {
            throw new IllegalStateException("Configure CAREGIVER_DOCUMENTS_GCS_BUCKET to use Cloud Storage.");
        }
        return bucket;
    }
}
