package com.carenest.backend.dto.response;

import com.carenest.backend.enums.ElderProfileStatus;
import com.carenest.backend.enums.Gender;

public record ElderResponse(
        String id,
        String fullName,
        Gender gender,
        ElderProfileStatus profileStatus) {}
