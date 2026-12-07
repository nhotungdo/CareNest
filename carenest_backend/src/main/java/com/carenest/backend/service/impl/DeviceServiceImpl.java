package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.DeviceRequest;
import com.carenest.backend.dto.response.DeviceResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.Device;
import com.carenest.backend.enums.DeviceType;
import com.carenest.backend.exception.NotImplementedException;
import com.carenest.backend.repository.DeviceRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.DeviceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DeviceServiceImpl implements DeviceService {
    private final DeviceRepository repository;
    private final UserDataAccess access;

    @Override
    public PageResponse<DeviceResponse> list(CustomUserDetails actor, Long userId, DeviceType deviceType, int page, int size) {
        Long ownerId = access.readableUserId(actor, userId);
        var pageable = ApiPage.of(page, size);
        var devices = deviceType == null ? repository.findByUser_Id(ownerId, pageable)
                : repository.findByUser_IdAndDeviceType(ownerId, deviceType, pageable);
        return PageResponse.from(devices.map(this::toResponse));
    }

    @Override
    public DeviceResponse register(CustomUserDetails actor, DeviceRequest request) {
        throw new NotImplementedException();
    }

    @Override
    public void remove(CustomUserDetails actor, Long id) {
        throw new NotImplementedException();
    }

    private DeviceResponse toResponse(Device entity) {
        return new DeviceResponse(
                entity.getId(),
                entity.getUser().getId(),
                entity.getDeviceType(),
                entity.getDeviceName(),
                entity.getBatteryLevel(),
                entity.getStatus(),
                entity.getLastSeenAt(),
                entity.getCreatedAt());
    }
}
