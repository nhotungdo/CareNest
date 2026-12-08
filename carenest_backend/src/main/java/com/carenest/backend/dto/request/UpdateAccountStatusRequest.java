package com.carenest.backend.dto.request;

import com.carenest.backend.enums.AccountStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateAccountStatusRequest(@NotNull AccountStatus status) {}
