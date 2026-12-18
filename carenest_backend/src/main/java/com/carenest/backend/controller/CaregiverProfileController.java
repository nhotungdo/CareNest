package com.carenest.backend.controller;

import com.carenest.backend.dto.request.CaregiverProfileRequest;
import com.carenest.backend.dto.request.CaregiverReviewRequest;
import com.carenest.backend.dto.request.CaregiverWorkAreaRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.CaregiverProfileResponse;
import com.carenest.backend.enums.CaregiverDocType;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CaregiverProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/caregiver-profiles")
@Tag(name = "Caregiver Profile")
@SecurityRequirement(name = "bearerAuth")
public class CaregiverProfileController {
    private final CaregiverProfileService profiles;

    @PostMapping("/{id}/review")
    @Operation(summary = "Approve or reject a submitted caregiver profile")
    public ApiResponse<CaregiverProfileResponse> review(@AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String id, @Valid @RequestBody CaregiverReviewRequest request) {
        return ApiResponse.ok(profiles.review(actor, id, request));
    }

    @GetMapping("/pending")
    @Operation(summary = "List submitted profiles awaiting Manager review")
    public ApiResponse<org.springframework.data.domain.Page<CaregiverProfileResponse>> pending(
            @AuthenticationPrincipal CustomUserDetails actor, org.springframework.data.domain.Pageable page) {
        return ApiResponse.ok(profiles.pending(actor, page));
    }

    @GetMapping("/me")
    @Operation(summary = "Read own caregiver profile")
    public ApiResponse<CaregiverProfileResponse> own(@AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(profiles.read(actor, actor.id()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Read a caregiver profile as its owner or reviewing Manager")
    public ApiResponse<CaregiverProfileResponse> read(@AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String id) {
        return ApiResponse.ok(profiles.read(actor, id));
    }

    @PutMapping("/me")
    @Operation(summary = "Update own unsubmitted caregiver profile")
    public ApiResponse<CaregiverProfileResponse> save(@AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody CaregiverProfileRequest request) {
        return ApiResponse.ok(profiles.save(actor, request));
    }

    @PutMapping("/me/work-area")
    @Operation(summary = "Update own work area after profile approval",
            description = "Send the detailed address and confirmed map point together when updating the location.")
    public ApiResponse<CaregiverProfileResponse> updateWorkArea(@AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody CaregiverWorkAreaRequest request) {
        return ApiResponse.ok(profiles.updateWorkArea(actor, request));
    }

    @PutMapping(value = "/me/documents/{type}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload or replace a PDF, JPEG or PNG document up to 10 MB")
    public ApiResponse<CaregiverProfileResponse> upload(@AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable CaregiverDocType type, @RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(profiles.upload(actor, type, file));
    }

    @PostMapping("/me/submit")
    @Operation(summary = "Submit a complete caregiver profile for review")
    public ApiResponse<CaregiverProfileResponse> submit(@AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody(required = false) CaregiverProfileRequest request) {
        return ApiResponse.ok(profiles.submit(actor, request));
    }

    @GetMapping("/{id}/documents/{type}")
    @Operation(summary = "Download a document as its owner or reviewing Manager")
    public ResponseEntity<byte[]> download(@AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String id, @PathVariable CaregiverDocType type) {
        byte[] file = profiles.download(actor, id, type);
        String extension = switch (Byte.toUnsignedInt(file[0])) {
            case 0x25 -> ".pdf";
            case 0xff -> ".jpg";
            default -> ".png";
        };
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(type.name() + extension).build().toString())
                .body(file);
    }
}
