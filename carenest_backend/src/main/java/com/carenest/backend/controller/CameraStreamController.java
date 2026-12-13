package com.carenest.backend.controller;

import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.entity.Camera;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.repository.CameraRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.CameraStreamService;
import com.carenest.backend.service.CameraStreamService.BinaryFrame;
import com.carenest.backend.service.CameraStreamService.SnapshotView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/camera-streams")
@RequiredArgsConstructor
public class CameraStreamController {
    private final CameraStreamService streamService;
    private final CameraRepository cameras;
    private final UserDataAccess access;

    public record CameraSnapshotRequest(
            @NotBlank String imageBase64,
            String publisherPeerId) {}

    @PostMapping("/{serialNumber}/snapshot")
    public ApiResponse<Void> uploadSnapshot(
            @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String serialNumber,
            @Valid @RequestBody CameraSnapshotRequest request) {
        enforceCameraAccess(actor, serialNumber);
        streamService.saveSnapshot(serialNumber, request.publisherPeerId(), request.imageBase64());
        return ApiResponse.ok(null);
    }

    @GetMapping("/{serialNumber}/snapshot")
    public ApiResponse<SnapshotView> getSnapshot(
            @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String serialNumber) {
        enforceCameraAccess(actor, serialNumber);
        return ApiResponse.ok(streamService.getSnapshot(serialNumber));
    }

    @PostMapping(value = "/{serialNumber}/frame", consumes = MediaType.IMAGE_JPEG_VALUE)
    public ResponseEntity<Void> uploadBinaryFrame(
            @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String serialNumber,
            @RequestBody byte[] jpegBytes) {
        enforceCameraAccess(actor, serialNumber);
        streamService.saveFrame(serialNumber, jpegBytes);
        return ResponseEntity.noContent().build();
    }

    @GetMapping(value = "/{serialNumber}/frame", produces = MediaType.IMAGE_JPEG_VALUE)
    public ResponseEntity<byte[]> getBinaryFrame(
            @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String serialNumber,
            @RequestParam(required = false, defaultValue = "0") long afterSeq) {
        enforceCameraAccess(actor, serialNumber);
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

    private void enforceCameraAccess(CustomUserDetails actor, String serialNumber) {
        if (actor == null) {
            return;
        }
        if (actor.role() == UserRole.STAFF || actor.role() == UserRole.MANAGER || actor.role() == UserRole.ADMIN) {
            return;
        }
        Optional<Camera> found = cameras.findFirstBySerialNumberIgnoreCase(serialNumber);
        found.ifPresent(cam -> access.requireElderAccess(actor, cam.getElder().getId()));
    }
}
