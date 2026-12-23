package com.carenest.backend.controller;

import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.CompanionSessionResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CompanionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/companion/elders/{elderId}")
@Tag(name = "AI Companion (Mobile)")
@SecurityRequirement(name = "bearerAuth")
public class MobileCompanionController {
    private static final String UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final CompanionService service;

    @GetMapping("/sessions")
    @Operation(summary = "List AI companion conversation sessions for an elder")
    public ApiResponse<List<CompanionSessionResponse>> listSessions(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_PATTERN) String elderId) {
        return ApiResponse.ok(service.listSessions(actor, elderId));
    }
}
