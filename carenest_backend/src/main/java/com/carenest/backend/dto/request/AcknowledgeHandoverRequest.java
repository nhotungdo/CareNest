package com.carenest.backend.dto.request;

import jakarta.validation.constraints.Size;

public record AcknowledgeHandoverRequest(
        @Size(max = 1000) String receiverNote) {}
