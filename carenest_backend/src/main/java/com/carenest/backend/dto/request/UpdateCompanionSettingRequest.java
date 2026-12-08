package com.carenest.backend.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record UpdateCompanionSettingRequest(
        @NotBlank
        @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
        String promptTemplateId,
        @NotBlank
        @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
        String voiceProfileId,
        @NotBlank @Size(max = 60) String companionName,
        @NotBlank @Size(max = 40) String elderHonorific,
        @NotBlank @Size(max = 40) String aiSelfPronoun,
        @NotNull @DecimalMin("0.75") @DecimalMax("1.20") BigDecimal speechRate,
        @NotNull @Min(0) @Max(100) Integer volumeLevel,
        @NotBlank @Pattern(regexp = "LOW|MEDIUM|HIGH") String micSensitivity,
        @NotNull Boolean wakeWordEnabled,
        @Size(max = 2000) String customFamilyInstructions,
        @NotNull Boolean autoEscalateDistress) {}
