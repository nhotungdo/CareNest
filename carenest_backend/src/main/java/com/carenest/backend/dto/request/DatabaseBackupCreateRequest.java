package com.carenest.backend.dto.request;

import jakarta.validation.constraints.Size;

public record DatabaseBackupCreateRequest(
        @Size(max = 160) String backupName,
        @Size(max = 20) String backupType) {
}
