package com.carenest.backend.dto.request;

import com.carenest.backend.enums.AccountStatus;

public record AdminAccountStatusRequest(
        Boolean locked,
        AccountStatus status) {

    public AdminAccountStatusRequest(Boolean locked) {
        this(locked, null);
    }

    public Boolean resolvedLocked() {
        if (locked != null) {
            return locked;
        }
        if (status != null) {
            return status == AccountStatus.LOCKED;
        }
        return null;
    }
}
