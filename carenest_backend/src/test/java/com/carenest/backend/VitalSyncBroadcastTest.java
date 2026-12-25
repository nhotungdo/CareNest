package com.carenest.backend;

import com.carenest.backend.dto.request.VitalSyncRequest;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.entity.VitalRecord;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.repository.EmergencyAlertRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.repository.VitalRecordRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.AlertStreamService;
import com.carenest.backend.service.MonitoringShiftService;
import com.carenest.backend.service.impl.VitalRecordServiceImpl;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VitalSyncBroadcastTest {
    @Mock private VitalRecordRepository vitalRepo;
    @Mock private SmartwatchRepository watchRepo;
    @Mock private EmergencyAlertRepository alertRepo;
    @Mock private MonitoringShiftService shiftService;
    @Mock private AlertStreamService streamService;
    @Mock private UserDataAccess access;

    @Test
    void syncBroadcastsVitalSyncedSseEventWithLatestWatchMetrics() {
        VitalRecordServiceImpl service = new VitalRecordServiceImpl(
                vitalRepo, watchRepo, alertRepo, shiftService, streamService, access);

        Elder elder = new Elder();
        elder.setId("elder-1");
        elder.setFullName("Bà Bùi Thị Lan");

        Smartwatch watch = new Smartwatch();
        watch.setId("watch-1");
        watch.setElder(elder);
        watch.setIsConnected(true);
        watch.setMinHeartRateSetup(50);
        watch.setMaxHeartRateSetup(120);
        watch.setMinSpo2Setup(92);

        when(watchRepo.findById("watch-1")).thenReturn(Optional.of(watch));
        when(vitalRepo.save(any(VitalRecord.class))).thenAnswer(inv -> {
            VitalRecord r = inv.getArgument(0);
            r.setId("vital-1");
            return r;
        });
        when(watchRepo.save(any(Smartwatch.class))).thenAnswer(inv -> inv.getArgument(0));

        CustomUserDetails actor = new CustomUserDetails("elder-1", "0900000001", UserRole.ELDER, true, false, null, "Bà Lan");
        service.sync(actor, new VitalSyncRequest("watch-1", 86, 97, 88, LocalDateTime.now(), "sample-1", false));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> payloadCaptor = ArgumentCaptor.forClass(Map.class);
        verify(streamService).broadcastCustomEvent(eq("vital.synced"), payloadCaptor.capture());

        Map<String, Object> payload = payloadCaptor.getValue();
        assertThat(payload.get("elderId")).isEqualTo("elder-1");
        assertThat(payload.get("heartRate")).isEqualTo(86);
        assertThat(payload.get("spo2")).isEqualTo(97);
        assertThat(payload.get("batteryPercent")).isEqualTo(88);
        assertThat(payload.get("watchOnline")).isEqualTo(true);
    }
}
