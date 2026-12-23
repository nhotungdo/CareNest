package com.carenest.backend.controller;

import com.carenest.backend.dto.request.DispatchEmergencyRequest;
import com.carenest.backend.dto.request.ResolveAlertRequest;
import com.carenest.backend.dto.request.SosTriggerRequest;
import com.carenest.backend.dto.request.VoiceVerificationReplyRequest;
import com.carenest.backend.dto.request.VoiceVerificationRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.EmergencyAlertDetailResponse;
import com.carenest.backend.dto.response.EmergencyAlertResponse;
import com.carenest.backend.dto.response.EmergencyDispatchLogResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.PendingVerificationResponse;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.AlertStreamService;
import com.carenest.backend.service.EmergencyAlertService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/emergency-alerts")
@Tag(name = "Emergency Alert")
@SecurityRequirement(name = "bearerAuth")
public class EmergencyAlertController {
    private static final String UUID_REGEX = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final EmergencyAlertService service;
    private final AlertStreamService streamService;

    /** Lấy danh sách cảnh báo khẩn cấp (lọc theo người cao tuổi, trạng thái, nguồn phát sinh). */
    @GetMapping
    @Operation(summary = "List alerts")
    public ApiResponse<PageResponse<EmergencyAlertResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam(required = false) @Pattern(regexp = UUID_REGEX) String elderId,
            @RequestParam(required = false) AlertStatus status,
            @RequestParam(required = false) AlertTriggerSource triggerSource,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.list(actor, elderId, status, triggerSource, page, size));
    }

    /** Mở kênh nhận cảnh báo thời gian thực qua Server-Sent Events (SSE). */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Stream alerts")
    public SseEmitter stream(@Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        return streamService.subscribe(actor);
    }

    /** Lấy câu hỏi xác minh đang chờ phản hồi cho ứng dụng đồng hồ / điện thoại theo người cao tuổi. */
    @GetMapping("/watch/pending-verification")
    @Operation(summary = "Get pending watch verification")
    public ApiResponse<PendingVerificationResponse> getPendingVerification(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam @Pattern(regexp = UUID_REGEX) String elderId) {
        return ApiResponse.ok(service.getPendingVerification(actor, elderId));
    }

    /** Xem chi tiết cảnh báo gồm hồ sơ người cao tuổi, camera, sinh tồn mới nhất và lịch sử xử lý. */
    @GetMapping("/{id}")
    @Operation(summary = "Get alert detail")
    public ApiResponse<EmergencyAlertDetailResponse> getDetail(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(service.getDetail(actor, id));
    }

    /** Kích hoạt cảnh báo SOS / Không phản hồi / Giả lập có chống trùng lặp trong 120 giây (201 mới, 200 nếu gộp trùng). */
    @PostMapping("/sos")
    @Operation(summary = "Trigger SOS")
    public ResponseEntity<ApiResponse<EmergencyAlertResponse>> triggerSos(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody SosTriggerRequest request) {
        EmergencyAlertResponse result = service.triggerSos(actor, request);
        HttpStatus status = Boolean.TRUE.equals(result.deduplicated()) ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(ApiResponse.ok(result));
    }

    /** Nhân viên trực tiếp nhận và khóa cảnh báo để tránh nhiều người cùng nhận trùng. */
    @PatchMapping("/{id}/acknowledge")
    @Operation(summary = "Acknowledge alert")
    public ApiResponse<EmergencyAlertResponse> acknowledge(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(service.acknowledge(actor, id));
    }

    /** Nhân viên trực gửi bộ câu hỏi xác minh 1 lần tới đồng hồ thông minh của người cao tuổi. */
    @PostMapping("/{id}/verify-voice")
    @Operation(summary = "Send watch voice verification")
    public ApiResponse<PendingVerificationResponse> sendVoiceVerification(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody(required = false) VoiceVerificationRequest request) {
        return ApiResponse.ok(service.sendVoiceVerification(actor, id, request));
    }

    /** Đồng hồ thông minh / người cao tuổi gửi phản hồi xác minh (SAFE / NEED_HELP / NO_REPLY). */
    @PostMapping("/{id}/verify-reply")
    @Operation(summary = "Reply watch voice verification")
    public ApiResponse<PendingVerificationResponse> replyVoiceVerification(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody VoiceVerificationReplyRequest request) {
        return ApiResponse.ok(service.replyVoiceVerification(actor, id, request));
    }

    /** Nhân viên trực ghi nhận điều phối cấp cứu 115 và thông báo người giám hộ. */
    @PostMapping("/{id}/dispatch")
    @Operation(summary = "Dispatch emergency 115")
    public ResponseEntity<ApiResponse<EmergencyDispatchLogResponse>> dispatchEmergency(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody(required = false) DispatchEmergencyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(service.dispatchEmergency(actor, id, request)));
    }

    /** Đóng sự cố cảnh báo hoặc đánh dấu báo động giả kèm lý do và ghi chú xử lý. */
    @PatchMapping("/{id}/resolve")
    @Operation(summary = "Resolve alert")
    public ApiResponse<EmergencyAlertResponse> resolve(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody(required = false) ResolveAlertRequest request) {
        return ApiResponse.ok(service.resolve(actor, id, request));
    }
}
