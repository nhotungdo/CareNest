package com.carenest.backend.dto.response;

import java.util.Map;

public record ErrorResponse(Map<String, String> fieldErrors) {}
