package com.carenest.backend.dto;

public record LocationPoint(Double latitude, Double longitude) {
    public boolean valid() {
        return latitude != null && latitude >= -90 && latitude <= 90
                && longitude != null && longitude >= -180 && longitude <= 180;
    }
}
