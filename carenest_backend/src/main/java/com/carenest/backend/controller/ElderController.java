package com.carenest.backend.controller;

import com.carenest.backend.dto.request.ElderGuardianLinkRequest;
import com.carenest.backend.dto.request.ElderManagementRequest;
import com.carenest.backend.dto.request.ElderUpsertRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.ElderResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ElderService;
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
@RequestMapping("/api/v1/elders")
@Tag(name = "Elder")
@SecurityRequirement(name = "bearerAuth")
public class ElderController {
    private static final String UUID_REGEX = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final ElderService service;

    @GetMapping
    @Operation(summary = "List scoped elderly profiles")
    public ApiResponse<PageResponse<ElderResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.list(actor, page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Read an elderly profile within caller scope")
    public ApiResponse<ElderResponse> get(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(service.get(actor, id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an elderly profile (FAMILY_MEMBER or MANAGER)")
    public ApiResponse<ElderResponse> create(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody ElderUpsertRequest request) {
        return ApiResponse.ok(service.create(actor, request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an elderly profile and emergency contacts (FAMILY_MEMBER or MANAGER)")
    public ApiResponse<ElderResponse> updateByFamily(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody ElderUpsertRequest request) {
        return ApiResponse.ok(service.updateByFamily(actor, id, request));
    }

    @PatchMapping("/{id}/management")
    @Operation(summary = "Update emergency contact, assigned monitoring staff, or profile status (MANAGER only)")
    public ApiResponse<ElderResponse> updateManagement(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody ElderManagementRequest request) {
        return ApiResponse.ok(service.updateManagement(actor, id, request));
    }

    @PostMapping("/{id}/guardians")
    @Operation(summary = "Link an additional guardian account to an elderly profile (FAMILY_MEMBER or MANAGER)")
    public ApiResponse<ElderResponse> addGuardian(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody ElderGuardianLinkRequest request) {
        return ApiResponse.ok(service.addGuardian(actor, id, request));
    }

    @DeleteMapping("/{id}/guardians/{guardianId}")
    @Operation(summary = "Unlink a guardian account from an elderly profile (FAMILY_MEMBER or MANAGER)")
    public ApiResponse<ElderResponse> removeGuardian(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @PathVariable @Pattern(regexp = UUID_REGEX) String guardianId) {
        return ApiResponse.ok(service.removeGuardian(actor, id, guardianId));
    }
}
