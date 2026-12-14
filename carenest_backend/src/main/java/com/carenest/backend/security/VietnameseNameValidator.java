package com.carenest.backend.security;

import com.carenest.backend.exception.BadRequestException;
import java.util.regex.Pattern;

public final class VietnameseNameValidator {
    private static final Pattern VIETNAMESE_NAME_PATTERN = Pattern.compile("^[\\p{L}]+(?:\\s+[\\p{L}]+)*$");

    private VietnameseNameValidator() {
    }

    public static String normalizeAndValidate(String rawName, String fieldLabel) {
        if (rawName == null || rawName.isBlank()) {
            throw new BadRequestException(fieldLabel + " không được để trống");
        }
        String normalized = rawName.trim().replaceAll("\\s+", " ");
        if (normalized.length() < 2 || normalized.length() > 120) {
            throw new BadRequestException(fieldLabel + " phải từ 2 đến 120 ký tự");
        }
        if (!VIETNAMESE_NAME_PATTERN.matcher(normalized).matches()) {
            throw new BadRequestException(fieldLabel + " chỉ được chứa chữ cái tiếng Việt và khoảng trắng, không chứa số hoặc ký tự đặc biệt");
        }
        return normalized;
    }
}
