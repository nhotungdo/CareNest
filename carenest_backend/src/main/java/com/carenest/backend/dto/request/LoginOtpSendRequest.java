package com.carenest.backend.dto.request;

import com.carenest.backend.enums.LoginMethod;
import com.carenest.backend.enums.UserRole;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginOtpSendRequest(
        @NotBlank @Size(max = 120) String identifier,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) @NotBlank @Size(max = 72) String password,
        UserRole accountType,
        LoginMethod loginMethod,
        @Size(max = 20) String channel) {

    @Override
    public String toString() {
        return "LoginOtpSendRequest[credentials redacted]";
    }
}
