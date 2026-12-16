package com.carenest.backend.controller;

import com.carenest.backend.dto.request.StaffAttendanceActionRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.StaffAttendanceResponse;
import com.carenest.backend.dto.response.StaffMyAttendanceResponse;
import com.carenest.backend.enums.AttendanceStatus;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.StaffAttendanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/staff-attendance")
@Tag(name = "Staff Shift Attendance")
@SecurityRequirement(name = "bearerAuth")
public class StaffAttendanceController {
    private static final String UUID_REGEX = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final StaffAttendanceService service;

    /** Staff xem phiên Check-in hiện tại và lịch sử vào/ra hôm nay. */
    @GetMapping("/me/current")
    @Operation(summary = "Get current staff attendance status and today logs")
    public ApiResponse<StaffMyAttendanceResponse> getMyCurrent(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(service.getMyCurrent(actor));
    }

    /** Staff bấm Check-in vào ca trực thủ công. */
    @PostMapping("/check-in")
    @Operation(summary = "Manual check-in for monitoring staff")
    public ApiResponse<StaffAttendanceResponse> checkIn(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody(required = false) StaffAttendanceActionRequest request) {
        return ApiResponse.ok(service.manualCheckIn(actor, request));
    }

    /** Staff bấm Check-out kết thúc ca trực thủ công. */
    @PostMapping("/check-out")
    @Operation(summary = "Manual check-out for monitoring staff")
    public ApiResponse<StaffAttendanceResponse> checkOut(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody(required = false) StaffAttendanceActionRequest request) {
        return ApiResponse.ok(service.manualCheckOut(actor, request));
    }

    /** Manager / Admin tra cứu lịch sử giờ đăng nhập (Check-in) và đăng xuất (Check-out) của Staff. */
    @GetMapping
    @Operation(summary = "List staff check-in/check-out attendance logs")
    public ApiResponse<PageResponse<StaffAttendanceResponse>> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) @Pattern(regexp = UUID_REGEX) String staffId,
            @RequestParam(required = false) AttendanceStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ApiResponse.ok(service.list(date, fromDate, toDate, staffId, status, page, size));
    }
}
