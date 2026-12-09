package com.carenest.backend.dto.request;

import com.carenest.backend.enums.AlertTriggerSource;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SosTriggerRequest(
        @NotNull @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String elderId,
        AlertTriggerSource triggerSource,
        Boolean isSimulated,
        Boolean watchVoiceAsked,
        Boolean elderRespondedOnWatch,
        @Size(max = 500) String description) {}
