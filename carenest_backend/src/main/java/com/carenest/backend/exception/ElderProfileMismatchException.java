package com.carenest.backend.exception;

import java.util.List;
import lombok.Getter;

@Getter
public class ElderProfileMismatchException extends RuntimeException {
    public record MismatchItem(
            String field,
            String label,
            String registeredValue,
            String extractedValue) {
    }

    private final List<MismatchItem> mismatches;

    public ElderProfileMismatchException(List<MismatchItem> mismatches) {
        super("Hồ sơ bệnh án không khớp");
        this.mismatches = mismatches;
    }
}
