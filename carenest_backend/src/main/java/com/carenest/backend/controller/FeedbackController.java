package com.carenest.backend.controller;

import com.carenest.backend.dto.request.FeedbackCreateRequest;
import com.carenest.backend.dto.request.FeedbackResolveRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.FeedbackResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.enums.FeedbackCategory;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.FeedbackService;
import com.carenest.backend.service.impl.FeedbackSheetArchiveService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/feedbacks")
@Tag(name = "Feedback")
@SecurityRequirement(name = "bearerAuth")
public class FeedbackController {
    private final FeedbackService service;

    @GetMapping
    @Operation(summary = "List scoped feedback records")
    public ApiResponse<PageResponse<FeedbackResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam(required = false) FeedbackCategory category,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.list(actor, category, page, size));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Submit feedback from mobile user")
    public ApiResponse<FeedbackResponse> create(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody FeedbackCreateRequest request) {
        return ApiResponse.ok(service.create(actor, request));
    }

    @PatchMapping("/{id}/acknowledge")
    @Operation(summary = "Handle and resolve a feedback item with optional note")
    public ApiResponse<FeedbackResponse> acknowledge(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String id,
            @Valid @RequestBody(required = false) FeedbackResolveRequest request) {
        return ApiResponse.ok(service.acknowledge(actor, id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Resolve a feedback item and delete it from the database")
    public ApiResponse<Void> deleteResolved(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String id) {
        service.deleteResolved(actor, id);
        return ApiResponse.ok(null);
    }

    @GetMapping("/archive-sheet")
    @Operation(summary = "Download archived feedbacks Excel sheet stored in Docker GCS")
    public ResponseEntity<byte[]> downloadArchiveSheet(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        byte[] bytes = service.downloadArchiveSheet(actor);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(FeedbackSheetArchiveService.XLSX_CONTENT_TYPE))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(FeedbackSheetArchiveService.ARCHIVE_FILE_NAME)
                                .build()
                                .toString())
                .body(bytes);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Read detailed feedback entry within caller scope")
    public ApiResponse<FeedbackResponse> get(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String id) {
        return ApiResponse.ok(service.get(actor, id));
    }
}
