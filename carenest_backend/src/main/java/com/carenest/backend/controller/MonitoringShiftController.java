package com.carenest.backend.controller;

import com.carenest.backend.dto.request.AutoScheduleRequest;
import com.carenest.backend.dto.request.ShiftRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.AutoScheduleResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.ShiftResponse;
import com.carenest.backend.enums.WorkShift;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.MonitoringShiftService;
import io.swagger.v3.oas.annotations.Parameter;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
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
@RequestMapping("/api/v1/shifts")
@Tag(name = "Monitoring Shift")
@SecurityRequirement(name = "bearerAuth")
public class MonitoringShiftController {
    private static final String UUID_REGEX = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final MonitoringShiftService service;

    /** Lấy danh sách ca trực của chính Staff đang đăng nhập. */
    @GetMapping("/me")
    @Operation(summary = "List my assigned shifts")
    public ApiResponse<PageResponse<ShiftResponse>> listMyShifts(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) WorkShift workShift,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size) {
        return ApiResponse.ok(service.list(date, workShift, actor.id(), page, size));
    }

    /** Lấy danh sách ca trực giám sát theo ngày, loại ca hoặc nhân viên. */
    @GetMapping
    @Operation(summary = "List shifts")
    public ApiResponse<PageResponse<ShiftResponse>> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) WorkShift workShift,
            @RequestParam(required = false) @Pattern(regexp = UUID_REGEX) String staffId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.list(date, workShift, staffId, page, size));
    }

    /** Tạo ca trực mới (kiểm tra tự động chống trùng lịch nhân viên và người cao tuổi). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create shift")
    public ApiResponse<ShiftResponse> create(@Valid @RequestBody ShiftRequest request) {
        return ApiResponse.ok(service.create(request));
    }

    /** Cập nhật thông tin ca trực và danh sách người cao tuổi phụ trách. */
    @PutMapping("/{id}")
    @Operation(summary = "Update shift")
    public ApiResponse<ShiftResponse> update(
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody ShiftRequest request) {
        return ApiResponse.ok(service.update(id, request));
    }

    /** Xóa ca trực theo UUID. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete shift")
    public void delete(@PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        service.delete(id);
    }

    /** Xem trước kế hoạch tự động xếp ca trực theo thuật toán (không ghi DB). */
    @PostMapping("/auto-schedule/preview")
    @Operation(summary = "Preview automatic shift schedule")
    public ApiResponse<AutoScheduleResponse> previewAutoSchedule(
            @Valid @RequestBody AutoScheduleRequest request) {
        return ApiResponse.ok(service.previewAutoSchedule(request));
    }

    /** Áp dụng và lưu kế hoạch tự động xếp ca trực vào hệ thống. */
    @PostMapping("/auto-schedule/apply")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Apply automatic shift schedule")
    public ApiResponse<AutoScheduleResponse> applyAutoSchedule(
            @Valid @RequestBody AutoScheduleRequest request) {
        return ApiResponse.ok(service.applyAutoSchedule(request));
    }
}
