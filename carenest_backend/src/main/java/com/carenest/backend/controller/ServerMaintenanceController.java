package com.carenest.backend.controller;

import com.carenest.backend.dto.request.CreateServerMaintenanceRequest;
import com.carenest.backend.dto.request.DatabaseBackupCreateRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.DatabaseBackupResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.ServerHealthResponse;
import com.carenest.backend.dto.response.ServerMaintenanceResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ServerMaintenanceService;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/server-maintenances")
@Tag(name = "Server Maintenance")
@SecurityRequirement(name = "bearerAuth")
public class ServerMaintenanceController {
    private static final String UUID_REGEX = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final ServerMaintenanceService service;

    @GetMapping
    @Operation(summary = "List server maintenance logs")
    public ApiResponse<PageResponse<ServerMaintenanceResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.list(actor, page, size));
    }

    @GetMapping("/health")
    @Operation(summary = "Read live Server, JVM, and MySQL Database health metrics")
    public ApiResponse<ServerHealthResponse> health(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(service.health(actor));
    }

    @PostMapping
    @Operation(summary = "Record a server maintenance operation")
    public ApiResponse<ServerMaintenanceResponse> create(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody CreateServerMaintenanceRequest request) {
        return ApiResponse.ok(service.create(actor, request));
    }

    @GetMapping("/backups")
    @Operation(summary = "List MySQL database backups")
    public ApiResponse<List<DatabaseBackupResponse>> listBackups(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(service.listBackups(actor));
    }

    @PostMapping("/backups")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a MySQL database backup snapshot")
    public ApiResponse<DatabaseBackupResponse> createBackup(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody(required = false) DatabaseBackupCreateRequest request) {
        return ApiResponse.ok(service.createBackup(actor, request));
    }

    @PostMapping("/backups/{id}/restore")
    @Operation(summary = "Restore & verify a database backup snapshot")
    public ApiResponse<DatabaseBackupResponse> restoreBackup(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(service.restoreBackup(actor, id));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Read a server maintenance record")
    public ApiResponse<ServerMaintenanceResponse> get(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(service.get(actor, id));
    }
}
