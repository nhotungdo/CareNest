package com.carenest.backend.controller;

import com.carenest.backend.dto.request.CreateFamilyLinkRequest;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.FamilyLinkResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.FamilyLinkService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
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
@RequestMapping("/api/v1/family-links")
@Tag(name = "Family links")
@SecurityRequirement(name = "bearerAuth")
public class FamilyLinkController {
    private final FamilyLinkService service;

    @GetMapping
    @Operation(summary = "List family links")
    public ApiResponse<PageResponse<FamilyLinkResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.list(actor, page, size));
    }

    @PostMapping
    @Operation(summary = "Create", description = "Authorization is pending. The route remains denied and the service placeholder returns HTTP 501 if enabled.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<FamilyLinkResponse> create(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody CreateFamilyLinkRequest request) {
        return ApiResponse.ok(service.create(actor, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Revoke a family link", description = "Authorization is pending. The route remains denied and the service placeholder returns HTTP 501 if enabled.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Positive Long id) {
        service.revoke(actor, id);
    }
}
