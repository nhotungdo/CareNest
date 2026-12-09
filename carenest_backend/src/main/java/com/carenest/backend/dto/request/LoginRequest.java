package com.carenest.backend.dto.request;

import com.carenest.backend.enums.LoginMethod;
import com.carenest.backend.enums.UserRole;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank @Size(max = 120) String identifier,
        @NotNull UserRole accountType,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) @NotBlank @Size(max = 72) String password,
        LoginMethod loginMethod,
        Boolean rememberMe) {

    public LoginRequest(String identifier, UserRole accountType, String password) {
        this(identifier, accountType, password, null, null);
    }

    @Override
    public String toString() {
        return "LoginRequest[credentials redacted]";
    }
}
