package com.carenest.backend;

import com.carenest.backend.entity.Device;
import com.carenest.backend.entity.Notification;
import com.carenest.backend.entity.User;
import com.carenest.backend.repository.DeviceRepository;
import com.carenest.backend.repository.NotificationRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.impl.DeviceServiceImpl;
import com.carenest.backend.service.impl.NotificationServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MapperAndServiceTest {
    @Mock DeviceRepository devices;
    @Mock UserDataAccess access;
    @Mock NotificationRepository notifications;

    @Test
    void deviceDtoOmitsStreamUrlAndSerialNumber() throws Exception {
        User owner = new User();
        owner.setId(12L);
        Device device = new Device();
        device.setId(8L);
        device.setUser(owner);
        device.setSerialNumber("serial");
        device.setStreamUrl("rtsp://camera/secret");

        var actor = new CustomUserDetails(owner);
        when(access.readableUserId(actor, null)).thenReturn(owner.getId());
        when(devices.findByUser_Id(eq(owner.getId()), any())).thenReturn(new PageImpl<>(List.of(device)));
        var service = new DeviceServiceImpl(devices, access);

        var dto = service.list(actor, null, null, 0, 20).items().getFirst();
        assertThat(dto.userId()).isEqualTo(12L);
        assertThat(new ObjectMapper().writeValueAsString(dto))
                .doesNotContain("streamUrl", "serialNumber", "rtsp://");
    }

    @Test
    void notificationsCanBeMarkedReadWithinTheOwnersScope() {
        User owner = new User();
        owner.setId(12L);
        Notification notification = new Notification();
        notification.setId(8L);
        when(notifications.findByIdAndUser_Id(8L, 12L)).thenReturn(Optional.of(notification));
        var service = new NotificationServiceImpl(notifications);

        assertThat(service.markRead(new CustomUserDetails(owner), 8L).isRead()).isTrue();
        assertThat(notification.getIsRead()).isTrue();
    }
}
