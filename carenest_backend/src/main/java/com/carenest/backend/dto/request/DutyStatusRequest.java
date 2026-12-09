package com.carenest.backend.dto.request;

import jakarta.validation.constraints.NotNull;

public record DutyStatusRequest(@NotNull Boolean isOnlineOnDuty) {}

