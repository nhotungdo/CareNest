package com.carenest.backend.controller;

import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.ElderMedicalRecordResponse;
import com.carenest.backend.dto.response.LatestMedicalSheetMetricsResponse;
import com.carenest.backend.entity.ElderMedicalAttachment;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ElderMedicalRecordService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/elders")
@Tag(name = "Elder Medical Records")
@SecurityRequirement(name = "bearerAuth")
public class ElderMedicalRecordController {
    private static final String UUID_REGEX = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final ElderMedicalRecordService service;

    @GetMapping("/{elderId}/medical-records")
    @Operation(summary = "List medical record attachments stored for an elderly profile")
    public ApiResponse<List<ElderMedicalRecordResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String elderId) {
        return ApiResponse.ok(service.list(actor, elderId));
    }

    @GetMapping("/{elderId}/medical-records/latest-sheet-metrics")
    @Operation(summary = "Read latest extracted medical metrics from the Excel sheet in fake-gcs-server")
    public ApiResponse<LatestMedicalSheetMetricsResponse> latestSheetMetrics(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String elderId) {
        return ApiResponse.ok(service.getLatestSheetMetrics(actor, elderId));
    }

    @PostMapping(value = "/{elderId}/medical-records", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Upload a medical record attachment to GCS emulator for an elderly profile")
    public ApiResponse<ElderMedicalRecordResponse> create(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String elderId,
            @RequestParam(value = "title", required = false) String title,
            @RequestParam(value = "conflictAction", required = false) String conflictAction,
            @RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(service.create(actor, elderId, title, file, conflictAction));
    }

    @GetMapping("/{elderId}/medical-records/{recordId}/file")
    @Operation(summary = "Download a medical record attachment after verifying access to that elder")
    public ResponseEntity<byte[]> download(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String elderId,
            @PathVariable @Pattern(regexp = UUID_REGEX) String recordId) {
        return buildFileResponse(service.download(actor, elderId, recordId));
    }

    @GetMapping("/medical-records/{recordId}/file")
    @Operation(summary = "Download a medical record attachment by file ID after verifying owner access")
    public ResponseEntity<byte[]> downloadById(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String recordId) {
        return buildFileResponse(service.downloadById(actor, recordId));
    }

    @GetMapping("/{elderId}/medical-records/{recordId}/sheet")
    @Operation(summary = "Download extracted medical metrics Excel sheet stored on fake-gcs-server")
    public ResponseEntity<byte[]> downloadSheet(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String elderId,
            @PathVariable @Pattern(regexp = UUID_REGEX) String recordId) {
        ElderMedicalRecordService.DownloadedAttachment downloaded = service.downloadSheet(actor, elderId, recordId);
        String sheetFilename = "chi-so-benh-an-" + recordId + ".xlsx";
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(sheetFilename).build().toString())
                .body(downloaded.bytes());
    }

    @DeleteMapping("/{elderId}/medical-records/{recordId}")
    @Operation(summary = "Delete a medical record attachment from GCS emulator and MySQL")
    public ApiResponse<Void> delete(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String elderId,
            @PathVariable @Pattern(regexp = UUID_REGEX) String recordId) {
        service.delete(actor, elderId, recordId);
        return ApiResponse.ok(null);
    }

    private ResponseEntity<byte[]> buildFileResponse(ElderMedicalRecordService.DownloadedAttachment downloaded) {
        ElderMedicalAttachment meta = downloaded.metadata();
        String filename = meta.getOriginalFileName() != null ? meta.getOriginalFileName() : "medical-record.pdf";
        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
        if (meta.getContentType() != null) {
            try {
                mediaType = MediaType.parseMediaType(meta.getContentType());
            } catch (IllegalArgumentException ignored) {
                mediaType = MediaType.APPLICATION_OCTET_STREAM;
            }
        }
        return ResponseEntity.ok()
                .contentType(mediaType)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(filename).build().toString())
                .body(downloaded.bytes());
    }
}
