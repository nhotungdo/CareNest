package com.carenest.backend.service.impl;

import com.carenest.backend.exception.BadRequestException;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Kết nối fake-gcs-server (mặc định http://localhost:4443) cho bucket hồ sơ bệnh lý Người cao tuổi.
 * Tham khảo mô hình CaregiverDocumentStorage: tự đảm bảo bucket tồn tại và lưu/tải/xóa theo objectKey.
 */
@Slf4j
@Service
public class ElderMedicalDocumentStorage {
    private final String endpoint;
    private final String projectId;
    private final String bucketName;
    private final HttpClient httpClient;
    private volatile boolean bucketVerified;

    public ElderMedicalDocumentStorage(
            @Value("${carenest.storage.gcs.endpoint:http://localhost:4443}") String endpoint,
            @Value("${carenest.storage.gcs.project-id:carenest-local}") String projectId,
            @Value("${carenest.storage.gcs.elder-medical-bucket:carenest-elder-medical-local}") String bucketName) {
        this.endpoint = normalizeBaseUrl(endpoint);
        this.projectId = (projectId == null || projectId.isBlank()) ? "carenest-local" : projectId.trim();
        this.bucketName = (bucketName == null || bucketName.isBlank())
                ? "carenest-elder-medical-local"
                : bucketName.trim();
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    public String bucketName() {
        return bucketName;
    }

    public String store(String objectKey, String contentType, byte[] bytes) {
        ensureBucketExists();
        String encodedKey = urlEncode(objectKey);
        URI uri = URI.create(endpoint + "/upload/storage/v1/b/" + urlEncode(bucketName)
                + "/o?uploadType=media&name=" + encodedKey);
        String resolvedContentType = (contentType == null || contentType.isBlank())
                ? "application/octet-stream"
                : contentType;
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", resolvedContentType)
                .POST(HttpRequest.BodyPublishers.ofByteArray(bytes))
                .build();
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new BadRequestException("Không thể lưu tệp lên GCS emulator (HTTP " + response.statusCode() + ")");
            }
            return objectKey;
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new BadRequestException("Không thể kết nối máy chủ lưu trữ GCS tại " + endpoint + ": " + ex.getMessage());
        }
    }

    public byte[] download(String objectKey) {
        String encodedKey = urlEncode(objectKey);
        URI uri = URI.create(endpoint + "/storage/v1/b/" + urlEncode(bucketName) + "/o/" + encodedKey + "?alt=media");
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(15))
                .GET()
                .build();
        try {
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() == 404) {
                throw new com.carenest.backend.exception.ResourceNotFoundException("Không tìm thấy tệp trên kho lưu trữ GCS");
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new BadRequestException("Không thể tải tệp từ GCS emulator (HTTP " + response.statusCode() + ")");
            }
            return response.body();
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new BadRequestException("Không thể kết nối máy chủ lưu trữ GCS tại " + endpoint + ": " + ex.getMessage());
        }
    }

    public void delete(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) {
            return;
        }
        String encodedKey = urlEncode(objectKey);
        URI uri = URI.create(endpoint + "/storage/v1/b/" + urlEncode(bucketName) + "/o/" + encodedKey);
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(10))
                .DELETE()
                .build();
        try {
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() != 404 && (response.statusCode() < 200 || response.statusCode() >= 300)) {
                log.warn("GCS delete returned HTTP {} for object {}", response.statusCode(), objectKey);
            }
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            log.warn("Failed to delete GCS object {}: {}", objectKey, ex.getMessage());
        }
    }

    private void ensureBucketExists() {
        if (bucketVerified) {
            return;
        }
        synchronized (this) {
            if (bucketVerified) {
                return;
            }
            try {
                URI checkUri = URI.create(endpoint + "/storage/v1/b/" + urlEncode(bucketName));
                HttpResponse<String> checkRes = httpClient.send(
                        HttpRequest.newBuilder(checkUri).timeout(Duration.ofSeconds(5)).GET().build(),
                        HttpResponse.BodyHandlers.ofString());
                if (checkRes.statusCode() == 404) {
                    URI createUri = URI.create(endpoint + "/storage/v1/b?project=" + urlEncode(projectId));
                    String body = "{\"name\":\"" + bucketName.replace("\"", "") + "\"}";
                    HttpResponse<String> createRes = httpClient.send(
                            HttpRequest.newBuilder(createUri)
                                    .timeout(Duration.ofSeconds(5))
                                    .header("Content-Type", "application/json")
                                    .POST(HttpRequest.BodyPublishers.ofString(body))
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
                    if (createRes.statusCode() != 409 && (createRes.statusCode() < 200 || createRes.statusCode() >= 300)) {
                        throw new BadRequestException("Không thể tạo bucket GCS " + bucketName + " (HTTP " + createRes.statusCode() + ")");
                    }
                } else if (checkRes.statusCode() < 200 || checkRes.statusCode() >= 300) {
                    throw new BadRequestException("Không thể kiểm tra bucket GCS " + bucketName + " (HTTP " + checkRes.statusCode() + ")");
                }
                bucketVerified = true;
            } catch (IOException | InterruptedException ex) {
                if (ex instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                throw new BadRequestException("Không thể kết nối máy chủ fake-gcs-server tại " + endpoint + ": " + ex.getMessage());
            }
        }
    }

    private String normalizeBaseUrl(String raw) {
        String trimmed = raw == null ? "http://localhost:4443" : raw.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    private String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
