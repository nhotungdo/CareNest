package com.carenest.backend.dto.request;

import com.carenest.backend.enums.LoginMethod;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AutoLoginRequest(
        @NotBlank @Size(max = 120) String identifier,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) @NotBlank @Size(max = 72) String password,
        @Size(max = 20) String channel,
        LoginMethod loginMethod,
        Boolean rememberMe) {

    public AutoLoginRequest(String identifier, String password, String channel) {
        this(identifier, password, channel, null, null);
    }

    @Override
    public String toString() {
        return "AutoLoginRequest[credentials redacted]";
    }
}
