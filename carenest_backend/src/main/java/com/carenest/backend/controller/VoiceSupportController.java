package com.carenest.backend.controller;

import com.carenest.backend.dto.request.EndVoiceSupportRequest;
import com.carenest.backend.dto.request.RequestVoiceSupportRequest;
import com.carenest.backend.dto.request.SendVoiceSupportMessageRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.VoiceSupportSessionResponse;
import com.carenest.backend.enums.VoiceSupportStatus;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.VoiceSupportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/voice-support")
@Tag(name = "Voice Support (UC-23)")
@SecurityRequirement(name = "bearerAuth")
public class VoiceSupportController {
    private static final String UUID_REGEX = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final VoiceSupportService service;

    /** Lấy danh sách phiên hỗ trợ giọng nói (Staff/Manager xem hàng đợi; Family/Elder lọc theo elderId). */
    @GetMapping
    @Operation(summary = "List voice support sessions")
    public ApiResponse<List<VoiceSupportSessionResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam(required = false) @Pattern(regexp = UUID_REGEX) String elderId,
            @RequestParam(required = false) VoiceSupportStatus status) {
        return ApiResponse.ok(service.list(actor, elderId, status));
    }

    /** Đồng hồ thông minh kiểm tra phiên hỗ trợ giọng nói đang mở của người cao tuổi. */
    @GetMapping("/watch/active")
    @Operation(summary = "Get active watch voice support session")
    public ApiResponse<VoiceSupportSessionResponse> getActiveForElder(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam @Pattern(regexp = UUID_REGEX) String elderId) {
        return ApiResponse.ok(service.getActiveForElder(actor, elderId));
    }

    /** Xem chi tiết phiên hỗ trợ giọng nói kèm danh sách lời thoại hai chiều. */
    @GetMapping("/{id}")
    @Operation(summary = "Get voice support session detail")
    public ApiResponse<VoiceSupportSessionResponse> getDetail(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(service.getDetail(actor, id));
    }

    /** Người cao tuổi / Đồng hồ chủ động yêu cầu kết nối hỗ trợ giọng nói với nhân viên trực (201 mới, 200 nếu đã có phiên mở). */
    @PostMapping("/request")
    @Operation(summary = "Request voice support from monitoring staff")
    public ResponseEntity<ApiResponse<VoiceSupportSessionResponse>> requestSupport(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody RequestVoiceSupportRequest request) {
        VoiceSupportSessionResponse result = service.requestSupport(actor, request);
        HttpStatus status = Boolean.TRUE.equals(result.deduplicated()) ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(ApiResponse.ok(result));
    }

    /** Nhân viên trực tiếp nhận và kết nối phiên hỗ trợ giọng nói. */
    @PatchMapping("/{id}/accept")
    @Operation(summary = "Accept voice support session")
    public ApiResponse<VoiceSupportSessionResponse> accept(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(service.accept(actor, id));
    }

    /** Gửi lượt lời thoại (giọng nói / transcript) hai chiều giữa Người cao tuổi và Staff. */
    @PostMapping("/{id}/messages")
    @Operation(summary = "Send message in voice support session")
    public ApiResponse<VoiceSupportSessionResponse> sendMessage(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody SendVoiceSupportMessageRequest request) {
        return ApiResponse.ok(service.sendMessage(actor, id, request));
    }

    /** Gửi bản ghi âm giọng nói thật (WAV/MP3/M4A/WebM) từ Website Staff truyền xuống Smartwatch hoặc ngược lại. */
    @PostMapping(value = "/{id}/voice", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Send real voice audio clip in voice support session")
    public ApiResponse<VoiceSupportSessionResponse> sendVoiceClip(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @RequestPart("audio") MultipartFile audio,
            @RequestParam(required = false) String messageText,
            @RequestParam(required = false) Integer audioDurationSec) {
        return ApiResponse.ok(service.sendVoiceClip(actor, id, audio, messageText, audioDurationSec));
    }

    /** Tải tệp âm thanh giọng nói thật của một tin nhắn thoại để phát trên Smartwatch hoặc Website. */
    @GetMapping("/messages/{messageId}/audio")
    @Operation(summary = "Stream or download voice support audio clip")
    public ResponseEntity<Resource> getMessageAudio(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String messageId) {
        VoiceSupportService.VoiceAudioPayload payload = service.getMessageAudio(actor, messageId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(payload.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + payload.filename() + "\"")
                .body(payload.resource());
    }

    /** Kết thúc hoặc hủy phiên hỗ trợ giọng nói kèm ghi chú tổng kết. */
    @PatchMapping("/{id}/end")
    @Operation(summary = "End voice support session")
    public ApiResponse<VoiceSupportSessionResponse> endSession(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody(required = false) EndVoiceSupportRequest request) {
        return ApiResponse.ok(service.endSession(actor, id, request));
    }

    /** Chuyển phiên hỗ trợ giọng nói thành Cảnh báo khẩn cấp SOS nếu phát hiện dấu hiệu nguy hiểm. */
    @PostMapping("/{id}/escalate")
    @Operation(summary = "Escalate voice support session to emergency alert")
    public ResponseEntity<ApiResponse<VoiceSupportSessionResponse>> escalate(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody(required = false) EndVoiceSupportRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(service.escalateToAlert(actor, id, request)));
    }
}
