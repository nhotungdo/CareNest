package com.carenest.backend.controller;

import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.enums.CaregiverSpecialtyGroup;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ServiceCoordinationService;
import com.carenest.backend.service.AutomaticAssignmentService;
import com.carenest.backend.service.ServiceCoordinationService.*;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/manager/service-coordination")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class ServiceCoordinationController {
    private final ServiceCoordinationService service;
    private final AutomaticAssignmentService assignment;

    @GetMapping("/jobs/{id}/matching")
    public ApiResponse<AutomaticAssignmentService.Progress> matching(@AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String id) {
        return ApiResponse.ok(assignment.progress(actor, id));
    }

    @PostMapping("/jobs/{id}/matching")
    public ApiResponse<AutomaticAssignmentService.Progress> startMatching(@AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String id) {
        return ApiResponse.ok(assignment.start(actor, id));
    }

    @GetMapping("/catalog")
    public ApiResponse<CatalogPage> catalog(@RequestParam(defaultValue = "") String search,
            @RequestParam(required = false) CaregiverSpecialtyGroup serviceGroup,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.catalog(search, serviceGroup, active, page, size));
    }

    @GetMapping("/catalog/{id}")
    public ApiResponse<ServiceItem> detail(@PathVariable String id) {
        return ApiResponse.ok(service.detail(id));
    }

    @PutMapping("/catalog/{id}/status")
    public ApiResponse<ServiceItem> setStatus(@PathVariable String id, @Valid @RequestBody ServiceStatus input) {
        return ApiResponse.ok(service.setStatus(id, input));
    }

    @PostMapping("/catalog")
    public ApiResponse<ServiceItem> create(@Valid @RequestBody NewService input) {
        return ApiResponse.ok(service.create(input));
    }

    @PutMapping("/catalog/{id}")
    public ApiResponse<ServiceItem> update(@PathVariable String id, @Valid @RequestBody ServiceInput input) {
        return ApiResponse.ok(service.update(id, input));
    }

    @GetMapping("/jobs")
    public ApiResponse<PageResponse<Job>> jobs(@AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.jobs(actor, search, page, size));
    }

    @GetMapping("/jobs/{id}/candidates")
    public ApiResponse<List<Candidate>> candidates(@AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String id) {
        return ApiResponse.ok(service.candidates(actor, id));
    }

    @PutMapping("/jobs/{id}/assignment")
    public ApiResponse<Job> assign(@AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String id, @Valid @RequestBody AssignmentInput input) {
        return ApiResponse.ok(service.assign(actor, id, input));
    }
}
