package com.carenest.backend.controller;

import com.carenest.backend.dto.request.DeviceRequestCreateRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.DeviceRequestResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.DeviceRequestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/device-requests")
@Tag(name = "DeviceRequest")
@SecurityRequirement(name = "bearerAuth")
public class DeviceRequestController {
    private static final String UUID_REGEX = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final DeviceRequestService service;

    @GetMapping
    @Operation(summary = "List device issue/support requests (ADMIN sees all, FAMILY_MEMBER sees own)")
    public ApiResponse<PageResponse<DeviceRequestResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ApiResponse.ok(service.list(actor, page, size));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Submit a broken/faulty device support request from guardian mobile app")
    public ApiResponse<DeviceRequestResponse> create(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody DeviceRequestCreateRequest request) {
        return ApiResponse.ok(service.create(actor, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Mark a device support request as resolved and remove it from database (ADMIN only)")
    public ApiResponse<Void> deleteResolved(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        service.deleteResolved(actor, id);
        return ApiResponse.ok(null);
    }
}
