package com.carenest.backend.dto.request;

import com.carenest.backend.enums.AlertTriggerSource;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

public record SosTriggerRequest(
        @NotNull @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String elderId,
        AlertTriggerSource triggerSource,
        Boolean isSimulated,
        Boolean watchVoiceAsked,
        Boolean elderRespondedOnWatch,
        @Size(max = 500) String description,
        @Size(max = 64) String clientEventId,
        LocalDateTime triggeredAt) {

    public SosTriggerRequest(
            String elderId,
            AlertTriggerSource triggerSource,
            Boolean isSimulated,
            Boolean watchVoiceAsked,
            Boolean elderRespondedOnWatch,
            String description) {
        this(elderId, triggerSource, isSimulated, watchVoiceAsked, elderRespondedOnWatch, description, null, null);
    }
}
