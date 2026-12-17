package com.carenest.backend.service.impl;

import com.carenest.backend.dto.LocationPoint;
import com.carenest.backend.entity.SystemConfig;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.repository.SystemConfigRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CareLocationStore {
    public static final String HOME = "CARE_HOME_POINT";
    public static final String CAREGIVER_WORK = "CAREGIVER_WORK_POINT";
    public static final String BOOKING = "CARE_CHECK_IN_POINT";

    private final SystemConfigRepository configs;
    private final ObjectMapper mapper;

    public LocationPoint read(String group, String id, String address) {
        if (id == null || address == null || address.isBlank()) {
            return null;
        }
        var config = configs.findByConfigGroupAndConfigKey(group, id)
                .filter(value -> Boolean.TRUE.equals(value.getIsActive())).orElse(null);
        if (config == null || config.getPayloadJson() == null) {
            return null;
        }
        try {
            var payload = mapper.readTree(config.getPayloadJson());
            if (!address.equals(payload.path("serviceAddress").textValue())
                    || !payload.path("latitude").isNumber() || !payload.path("longitude").isNumber()) {
                return null;
            }
            var point = new LocationPoint(payload.path("latitude").doubleValue(),
                    payload.path("longitude").doubleValue());
            return point.valid() ? point : null;
        } catch (JsonProcessingException ignored) {
            return null;
        }
    }

    public void save(String group, String id, String address, LocationPoint point) {
        if (!point.valid() || address == null || address.isBlank()) {
            throw new BadRequestException("Địa chỉ hoặc tọa độ đã chọn không hợp lệ.");
        }
        var config = configs.findByConfigGroupAndConfigKey(group, id).orElseGet(SystemConfig::new);
        config.setConfigGroup(group);
        config.setConfigKey(id);
        config.setIsActive(true);
        config.setPayloadJson(mapper.createObjectNode().put("serviceAddress", address)
                .put("latitude", point.latitude()).put("longitude", point.longitude()).toString());
        configs.save(config);
    }
}
