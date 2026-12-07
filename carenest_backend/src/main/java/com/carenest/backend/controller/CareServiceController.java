package com.carenest.backend.controller;

import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.CareServiceResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.service.CareServiceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/services")
@Tag(name = "Care services")
public class CareServiceController {
    private final CareServiceService service;

    @GetMapping
    @Operation(summary = "List care services")
    public ApiResponse<PageResponse<CareServiceResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.list(page, size));
    }
}
