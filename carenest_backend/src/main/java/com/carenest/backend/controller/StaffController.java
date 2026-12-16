package com.carenest.backend.controller;

import com.carenest.backend.dto.request.AssignStaffEldersRequest;
import com.carenest.backend.dto.request.CreateStaffRequest;
import com.carenest.backend.dto.request.DutyStatusRequest;
import com.carenest.backend.dto.request.UpdateStaffRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.AssignedElderResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.StaffResponse;
import com.carenest.backend.enums.WorkShift;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.MonitoringShiftService;
import com.carenest.backend.service.StaffService;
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
import org.springframework.validation.annotation.Validated;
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

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/staffs")
@Tag(name = "Staff")
@SecurityRequirement(name = "bearerAuth")
public class StaffController {
    private static final String UUID_REGEX = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final StaffService service;
    private final MonitoringShiftService shiftService;

    /** Lấy danh sách nhân viên trực có lọc theo ca làm việc và trạng thái Online. */
    @GetMapping
    @Operation(summary = "List staff")
    public ApiResponse<PageResponse<StaffResponse>> list(
            @RequestParam(required = false) WorkShift workShift,
            @RequestParam(required = false) Boolean onlineOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ApiResponse.ok(service.list(workShift, onlineOnly, page, size));
    }

    /** Lấy danh sách người cao tuổi đang được phân công cho nhân viên trực đăng nhập hiện tại. */
    @GetMapping("/me/elders")
    @Operation(summary = "List assigned elders")
    public ApiResponse<List<AssignedElderResponse>> myAssignedElders(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(shiftService.listMyAssignedElders(actor));
    }

    /** Xem danh sách ID hộ người cao tuổi đã được phân công cho một nhân viên trực. */
    @GetMapping("/{id}/assigned-elders")
    @Operation(summary = "List assigned elder IDs for a staff member")
    public ApiResponse<List<String>> getAssignedElders(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(service.getAssignedElderIds(actor, id));
    }

    /** Bước 1: Manager phân công danh sách hộ người cao tuổi cần giám sát cho nhân viên trực. */
    @PutMapping("/{id}/assigned-elders")
    @Operation(summary = "Assign monitoring households to a staff member")
    public ApiResponse<StaffResponse> assignElders(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody AssignStaffEldersRequest request) {
        return ApiResponse.ok(service.assignElders(actor, id, request));
    }

    /** Xem chi tiết hồ sơ một nhân viên trực theo UUID. */
    @GetMapping("/{id}")
    @Operation(summary = "Get staff")
    public ApiResponse<StaffResponse> get(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(service.get(actor, id));
    }

    /** Tạo mới tài khoản và hồ sơ nhân viên trực. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create staff")
    public ApiResponse<StaffResponse> create(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody CreateStaffRequest request) {
        return ApiResponse.ok(service.create(actor, request));
    }

    /** Cập nhật thông tin hồ sơ nhân viên trực theo UUID. */
    @PutMapping("/{id}")
    @Operation(summary = "Update staff")
    public ApiResponse<StaffResponse> update(
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody UpdateStaffRequest request) {
        return ApiResponse.ok(service.update(id, request));
    }

    /** Cập nhật trạng thái đang trực (Online/Offline) của nhân viên. */
    @PatchMapping("/{id}/duty-status")
    @Operation(summary = "Update duty status")
    public ApiResponse<StaffResponse> updateDutyStatus(
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody DutyStatusRequest request) {
        return ApiResponse.ok(service.updateDutyStatus(id, request));
    }

    /** Khóa hoặc mở khóa tài khoản nhân viên trực (ACTIVE/LOCKED). */
    @PatchMapping("/{id}/account-status")
    @Operation(summary = "Toggle account status")
    public ApiResponse<StaffResponse> toggleAccountStatus(
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(service.toggleAccountStatus(id));
    }
}
