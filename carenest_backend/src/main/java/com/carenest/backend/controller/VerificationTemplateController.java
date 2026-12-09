package com.carenest.backend.controller;

import com.carenest.backend.dto.request.ReorderTemplateRequest;
import com.carenest.backend.dto.request.VerificationTemplateRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.VerificationTemplateResponse;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.VerificationTemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/verification-templates")
@Tag(name = "Verification Template")
@SecurityRequirement(name = "bearerAuth")
public class VerificationTemplateController {
    private static final String UUID_REGEX = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final VerificationTemplateService service;

    /** Lấy danh sách mẫu câu hỏi xác minh (lọc theo nguồn cảnh báo và trạng thái kích hoạt). */
    @GetMapping
    @Operation(summary = "List verification templates")
    public ApiResponse<List<VerificationTemplateResponse>> list(
            @RequestParam(required = false) AlertTriggerSource triggerSource,
            @RequestParam(required = false) Boolean activeOnly) {
        return ApiResponse.ok(service.list(triggerSource, activeOnly));
    }

    /** Tạo mới bộ mẫu câu hỏi xác minh giả lập. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create verification template")
    public ApiResponse<VerificationTemplateResponse> create(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody VerificationTemplateRequest request) {
        return ApiResponse.ok(service.create(actor, request));
    }

    /** Cập nhật nội dung và danh sách câu hỏi của một bộ mẫu. */
    @PutMapping("/{id}")
    @Operation(summary = "Update verification template")
    public ApiResponse<VerificationTemplateResponse> update(
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody VerificationTemplateRequest request) {
        return ApiResponse.ok(service.update(id, request));
    }

    /** Sắp xếp thứ tự hiển thị (lên/xuống) của bộ mẫu câu hỏi. */
    @PatchMapping("/{id}/reorder")
    @Operation(summary = "Reorder verification template")
    public ApiResponse<VerificationTemplateResponse> reorder(
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody ReorderTemplateRequest request) {
        return ApiResponse.ok(service.reorder(id, request));
    }

    /** Bật/tắt kích hoạt mẫu câu hỏi xác minh. */
    @PatchMapping("/{id}/toggle")
    @Operation(summary = "Toggle verification template")
    public ApiResponse<VerificationTemplateResponse> toggle(
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(service.toggleActive(id));
    }

    /** Xóa mẫu câu hỏi xác minh theo UUID. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete verification template")
    public void delete(@PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        service.delete(id);
    }
}
