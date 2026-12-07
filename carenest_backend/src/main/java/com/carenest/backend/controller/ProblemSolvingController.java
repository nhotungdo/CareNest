package com.carenest.backend.controller;

import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.ProblemSolvingResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ProblemSolvingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/problem-solvings")
@Tag(name = "Problem Solving")
@SecurityRequirement(name = "bearerAuth")
public class ProblemSolvingController {
    private final ProblemSolvingService service;

    @GetMapping("/{id}")
    @Operation(summary = "Scaffold for a future scoped read", description = "Access is denied until resource-level authorization is implemented.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied")
    public ApiResponse<ProblemSolvingResponse> get(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String id) {
        return ApiResponse.ok(service.get(actor, id));
    }
}
