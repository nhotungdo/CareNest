package com.carenest.backend.controller;

import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.entity.Camera;
import com.carenest.backend.enums.CameraStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.repository.CameraRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CameraAiVisionService;
import com.carenest.backend.service.CameraAiVisionService.CameraAiAnalysisResult;
import com.carenest.backend.service.CameraRecordingService;
import com.carenest.backend.service.CameraRecordingService.CameraRecordingView;
import com.carenest.backend.service.CameraRecordingService.StoredVideo;
import com.carenest.backend.service.CameraStreamService;
import com.carenest.backend.service.CameraStreamService.BinaryFrame;
import com.carenest.backend.service.CameraStreamService.SnapshotView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.BlockingDeque;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@RestController
@RequestMapping("/api/v1/camera-streams")
@RequiredArgsConstructor
public class CameraStreamController {
    private static final MediaType MJPEG_MEDIA_TYPE =
            MediaType.parseMediaType("multipart/x-mixed-replace;boundary=frame");

    private final CameraStreamService streamService;
    private final CameraRecordingService recordingService;
    private final CameraAiVisionService aiVisionService;
    private final CameraRepository cameras;

    public record CameraSnapshotRequest(
            @NotBlank String imageBase64,
            String publisherPeerId) {}

    @PostMapping("/{serialNumber}/snapshot")
    public ApiResponse<Void> uploadSnapshot(
            @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String serialNumber,
            @Valid @RequestBody CameraSnapshotRequest request) {
        streamService.saveSnapshot(serialNumber, request.publisherPeerId(), request.imageBase64());
        return ApiResponse.ok(null);
    }

    @GetMapping("/{serialNumber}/snapshot")
    public ApiResponse<SnapshotView> getSnapshot(
            @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String serialNumber) {
        enforceLiveMobileFeedAllowed(actor, serialNumber);
        return ApiResponse.ok(streamService.getSnapshot(serialNumber));
    }

    @PostMapping(value = "/{serialNumber}/frame", consumes = MediaType.IMAGE_JPEG_VALUE)
    public ResponseEntity<Void> uploadBinaryFrame(
            @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String serialNumber,
            @RequestBody byte[] jpegBytes) {
        streamService.saveFrame(serialNumber, jpegBytes);
        return ResponseEntity.noContent().build();
    }

    @GetMapping(value = "/{serialNumber}/frame", produces = MediaType.IMAGE_JPEG_VALUE)
    public ResponseEntity<byte[]> getBinaryFrame(
            @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String serialNumber,
            @RequestParam(required = false, defaultValue = "0") long afterSeq) {
        enforceLiveMobileFeedAllowed(actor, serialNumber);
        BinaryFrame frame = streamService.getFrame(serialNumber);
        if (frame == null || (afterSeq > 0 && frame.seq() <= afterSeq)) {
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("X-Frame-Seq", String.valueOf(frame.seq()))
                .contentType(MediaType.IMAGE_JPEG)
                .body(frame.bytes());
    }

    @GetMapping(value = "/{serialNumber}/mjpeg", produces = "multipart/x-mixed-replace;boundary=frame")
    public ResponseEntity<StreamingResponseBody> streamMjpeg(
            @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String serialNumber) {
        enforceLiveMobileFeedAllowed(actor, serialNumber);
        StreamingResponseBody body = outputStream -> {
            BlockingDeque<byte[]> queue = streamService.subscribeMjpeg(serialNumber);
            try {
                while (!Thread.currentThread().isInterrupted()) {
                    byte[] jpeg = queue.poll(5, TimeUnit.SECONDS);
                    if (jpeg == null) {
                        continue;
                    }
                    String header = "--frame\r\nContent-Type: image/jpeg\r\nContent-Length: "
                            + jpeg.length + "\r\n\r\n";
                    outputStream.write(header.getBytes(StandardCharsets.US_ASCII));
                    outputStream.write(jpeg);
                    outputStream.write("\r\n".getBytes(StandardCharsets.US_ASCII));
                    outputStream.flush();
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            } catch (IOException ignored) {
                // Client closed stream
            } finally {
                streamService.unsubscribeMjpeg(serialNumber, queue);
            }
        };
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MJPEG_MEDIA_TYPE)
                .body(body);
    }

    /** Tự động lưu 1 đoạn video ghi hình từ Camera (WebM/MP4). */
    @PostMapping(
            value = "/{serialNumber}/recordings",
            consumes = {"video/webm", "video/mp4", MediaType.APPLICATION_OCTET_STREAM_VALUE})
    public ApiResponse<CameraRecordingView> uploadRecording(
            @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String serialNumber,
            @RequestParam(defaultValue = "15") int durationSeconds,
            @RequestParam(defaultValue = "AUTO") String triggerType,
            @RequestHeader(value = "Content-Type", required = false) String contentType,
            @RequestBody byte[] videoBytes) {
        return ApiResponse.ok(recordingService.saveRecording(
                serialNumber, videoBytes, contentType, durationSeconds, triggerType));
    }

    /** Danh sách các đoạn video đã tự động ghi hình (hỗ trợ lọc theo ngày YYYY-MM-DD cho thanh tua 0h–24h). */
    @GetMapping("/{serialNumber}/recordings")
    public ApiResponse<List<CameraRecordingView>> listRecordings(
            @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String serialNumber,
            @RequestParam(required = false) String date,
            @RequestParam(defaultValue = "20") int limit) {
        if (date != null && !date.isBlank()) {
            return ApiResponse.ok(recordingService.listRecordingsByDate(serialNumber, date, limit));
        }
        return ApiResponse.ok(recordingService.listRecordings(serialNumber, limit));
    }

    /** Phát lại file video đã ghi hình (hỗ trợ HTTP Range / tua video). */
    @GetMapping("/{serialNumber}/recordings/{recordingId}/video")
    public ResponseEntity<Resource> streamRecordedVideo(
            @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String serialNumber,
            @PathVariable String recordingId) {
        StoredVideo video = recordingService.loadVideo(serialNumber, recordingId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(video.mimeType()))
                .contentLength(video.sizeBytes())
                .body(video.resource());
    }

    /** Phân tích khung hình Camera bằng Gemini Vision AI để phát hiện sự cố khẩn cấp. */
    @PostMapping(value = "/{serialNumber}/ai-analyze", consumes = MediaType.IMAGE_JPEG_VALUE)
    public ApiResponse<CameraAiAnalysisResult> analyzeFrameWithGemini(
            @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String serialNumber,
            @RequestBody byte[] jpegBytes) {
        return ApiResponse.ok(aiVisionService.analyzeFrame(serialNumber, jpegBytes));
    }

    /** Lưu ảnh chụp sự cố tại thời điểm cảnh báo (từ video/webcam) để Staff & Gia đình xem lại. */
    @PostMapping(value = "/alerts/{alertId}/snapshot", consumes = MediaType.IMAGE_JPEG_VALUE)
    public ResponseEntity<Void> uploadAlertSnapshot(
            @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String alertId,
            @RequestBody byte[] jpegBytes) {
        streamService.saveAlertSnapshot(alertId, jpegBytes);
        return ResponseEntity.noContent().build();
    }

    /** Tải ảnh chụp sự cố đã lưu cho cảnh báo; trả về 204 nếu chưa có ảnh chụp. */
    @GetMapping(value = "/alerts/{alertId}/snapshot", produces = MediaType.IMAGE_JPEG_VALUE)
    public ResponseEntity<byte[]> getAlertSnapshot(
            @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String alertId) {
        byte[] bytes = streamService.getAlertSnapshot(alertId);
        if (bytes == null || bytes.length == 0) {
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.IMAGE_JPEG)
                .body(bytes);
    }

    private Camera findCamera(String serialNumber) {
        return cameras.findFirstBySerialNumberIgnoreCase(serialNumber).orElse(null);
    }

    private void enforceLiveMobileFeedAllowed(CustomUserDetails actor, String serialNumber) {
        Camera cam = findCamera(serialNumber);
        if (actor == null || cam == null) {
            return;
        }
        if (actor.role() == UserRole.FAMILY_MEMBER || actor.role() == UserRole.ELDER) {
            if (!Boolean.TRUE.equals(cam.getSendToMobileEnabled()) || cam.getStatus() != CameraStatus.ONLINE) {
                throw new ForbiddenException();
            }
        }
    }
}
