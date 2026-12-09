package com.carenest.backend.controller;

import com.carenest.backend.dto.request.AcknowledgeHandoverRequest;
import com.carenest.backend.dto.request.CreateShiftHandoverRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.ShiftBriefingResponse;
import com.carenest.backend.dto.response.ShiftHandoverResponse;
import com.carenest.backend.enums.WorkShift;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ShiftHandoverService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
@RequestMapping("/api/v1/shift-handovers")
@Tag(name = "Shift Handover")
@SecurityRequirement(name = "bearerAuth")
public class ShiftHandoverController {
    private static final String UUID_REGEX = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final ShiftHandoverService service;

    /** Tổng hợp dữ liệu họp ca theo ngày và loại ca trực trực tiếp từ cơ sở dữ liệu. */
    @GetMapping("/briefing")
    @Operation(summary = "Get shift briefing dashboard")
    public ApiResponse<ShiftBriefingResponse> briefing(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) WorkShift workShift) {
        return ApiResponse.ok(service.getBriefing(actor, date, workShift));
    }

    /** Lấy danh sách lịch sử biên bản họp ca & bàn giao ca. */
    @GetMapping
    @Operation(summary = "List shift handovers")
    public ApiResponse<List<ShiftHandoverResponse>> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) WorkShift workShift) {
        return ApiResponse.ok(service.list(date, workShift));
    }

    /** Nhân viên trực lập biên bản bàn giao ca cho ca kế tiếp. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create shift handover")
    public ApiResponse<ShiftHandoverResponse> create(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody CreateShiftHandoverRequest request) {
        return ApiResponse.ok(service.create(actor, request));
    }

    /** Nhân viên ca sau xác nhận đã tiếp nhận bàn giao ca. */
    @PatchMapping("/{id}/acknowledge")
    @Operation(summary = "Acknowledge shift handover")
    public ApiResponse<ShiftHandoverResponse> acknowledge(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody(required = false) AcknowledgeHandoverRequest request) {
        return ApiResponse.ok(service.acknowledge(actor, id, request));
    }
}
