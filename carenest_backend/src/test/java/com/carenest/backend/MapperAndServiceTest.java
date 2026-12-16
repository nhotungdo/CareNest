package com.carenest.backend;

import com.carenest.backend.dto.request.DeviceInventoryImportRequest;
import com.carenest.backend.dto.request.ReminderRequest;
import com.carenest.backend.dto.request.SmartwatchThresholdRequest;
import com.carenest.backend.dto.request.VitalSyncRequest;
import com.carenest.backend.entity.DeviceInventory;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.EmergencyAlert;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.entity.VitalRecord;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.enums.DeviceInventoryType;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.repository.CameraRepository;
import com.carenest.backend.repository.DeviceInventoryRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.EmergencyAlertRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.repository.VitalRecordRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.PackagePolicyAndRevenueService;
import com.carenest.backend.service.impl.CameraServiceImpl;
import com.carenest.backend.service.impl.DevicePackageServiceImpl;
import com.carenest.backend.service.impl.SmartwatchServiceImpl;
import com.carenest.backend.service.impl.VitalRecordServiceImpl;
import jakarta.validation.Validation;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MapperAndServiceTest {
    private static final String ACCOUNT = "96c79a18-9ced-4a6f-8826-d45a923dcfac";
    private static final String ELDER = "ff1ebae2-935a-46ae-89eb-1918ac0868a4";
    private static final String WATCH = "10000000-0000-0000-0000-000000000001";

    @Test
    void staffMustHaveAnAssignmentAndAdminHasNoGlobalElderAccess() {
        var elders = mock(ElderRepository.class);
        var access = new UserDataAccess(elders);
        assertThatThrownBy(() -> access.requireElderAccess(actor(UserRole.ADMIN), ELDER))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(elders);
        assertThatThrownBy(() -> access.requireElderAccess(actor(UserRole.STAFF), ELDER))
                .isInstanceOf(ForbiddenException.class);
        when(elders.existsByIdAndAssignedStaff_Id(ELDER, ACCOUNT)).thenReturn(true);
        access.requireElderAccess(actor(UserRole.STAFF), ELDER);
    }

    @Test
    void reminderTimeUsesStrictHoursAndMinutesAndCameraRequiresScope() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertThat(validator.validate(new ReminderRequest(ELDER, ACCOUNT, "Reminder", "Prompt", "08:00")))
                    .isEmpty();
            assertThat(validator.validate(new ReminderRequest(ELDER, ACCOUNT, "Reminder", "Prompt", "24:00")))
                    .extracting(v -> v.getPropertyPath().toString()).containsExactly("remindTime");
        }
        var cameras = mock(CameraRepository.class);
        var elders = mock(ElderRepository.class);
        var inventory = mock(DeviceInventoryRepository.class);
        var watches = mock(SmartwatchRepository.class);
        var vitals = mock(VitalRecordRepository.class);
        var cameraService = new CameraServiceImpl(cameras, elders, inventory, watches, vitals, new UserDataAccess(elders));
        assertThatThrownBy(() -> cameraService.list(actor(UserRole.STAFF), ELDER, 0, 10))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void smartwatchThresholdsValidateRangeAndVitalSyncTriggersAlertOnViolation() {
        var elders = mock(ElderRepository.class);
        var watches = mock(SmartwatchRepository.class);
        var vitals = mock(VitalRecordRepository.class);
        var alerts = mock(EmergencyAlertRepository.class);
        var access = new UserDataAccess(elders);
        var manager = actor(UserRole.MANAGER);

        var elder = new Elder();
        elder.setId(ELDER);
        var watch = new Smartwatch();
        watch.setId(WATCH);
        watch.setElder(elder);
        watch.setSerialNumber("WATCH-AI-HN-001");
        watch.setIsConnected(true);
        watch.setMinHeartRateSetup(55);
        watch.setMaxHeartRateSetup(110);
        watch.setMinSpo2Setup(94);

        when(elders.existsByIdAndManagedByManager_Id(ELDER, ACCOUNT)).thenReturn(true);
        when(watches.findById(WATCH)).thenReturn(Optional.of(watch));
        when(watches.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(vitals.save(any())).thenAnswer(inv -> {
            VitalRecord r = inv.getArgument(0);
            r.setId("20000000-0000-0000-0000-000000000001");
            return r;
        });
        when(alerts.save(any())).thenAnswer(inv -> {
            EmergencyAlert a = inv.getArgument(0);
            a.setId("30000000-0000-0000-0000-000000000001");
            return a;
        });

        var watchService = new SmartwatchServiceImpl(watches, elders, mock(DeviceInventoryRepository.class), access);
        assertThatThrownBy(() -> watchService.updateThresholds(manager, WATCH, new SmartwatchThresholdRequest(115, 90, 94)))
                .isInstanceOf(BadRequestException.class);

        var vitalService = new VitalRecordServiceImpl(
                vitals,
                watches,
                alerts,
                mock(com.carenest.backend.service.MonitoringShiftService.class),
                mock(com.carenest.backend.service.AlertStreamService.class),
                access);
        var res = vitalService.sync(manager, new VitalSyncRequest(WATCH, 128, 91, 82));
        assertThat(res.isViolated()).isTrue();
        assertThat(res.alertTriggered()).isTrue();
        assertThat(res.emergencyAlertId()).isEqualTo("30000000-0000-0000-0000-000000000001");

        var alertCaptor = ArgumentCaptor.forClass(EmergencyAlert.class);
        verify(alerts).save(alertCaptor.capture());
        assertThat(alertCaptor.getValue().getTriggerSource()).isEqualTo(AlertTriggerSource.WATCH_VITAL_VIOLATION);
        assertThat(alertCaptor.getValue().getAlertStatus()).isEqualTo(AlertStatus.NEW);
    }

    @Test
    void managerCanAccessMobileCreatedElderWithoutAssignedManager() {
        var elders = mock(ElderRepository.class);
        var access = new UserDataAccess(elders);
        var manager = actor(UserRole.MANAGER);

        when(elders.existsByIdAndManagedByManager_Id(ELDER, ACCOUNT)).thenReturn(false);
        when(elders.existsById(ELDER)).thenReturn(true);
        access.requireElderAccess(manager, ELDER);

        when(elders.existsById(ELDER)).thenReturn(false);
        assertThatThrownBy(() -> access.requireElderAccess(manager, ELDER))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void deviceInventoryImportRejectsDuplicatesAndExportProducesValidXlsx() throws Exception {
        var inventoryRepo = mock(DeviceInventoryRepository.class);
        var elders = mock(ElderRepository.class);
        var cameras = mock(CameraRepository.class);
        var watches = mock(SmartwatchRepository.class);
        var policy = mock(PackagePolicyAndRevenueService.class);
        var service = new DevicePackageServiceImpl(
                inventoryRepo, elders, cameras, watches, new UserDataAccess(elders), policy);
        var admin = actor(UserRole.ADMIN);

        var existingCam = new DeviceInventory();
        existingCam.setId("40000000-0000-0000-0000-000000000001");
        existingCam.setDeviceType(DeviceInventoryType.CAMERA);
        existingCam.setSerialNumber("CAM-AI-001");
        existingCam.setModelName("CareNest Cam Pro 2K");
        existingCam.setCreatedAt(LocalDateTime.of(2026, 12, 16, 10, 0, 0));

        when(inventoryRepo.findAllByOrderByDeviceTypeAscSerialNumberAsc()).thenReturn(List.of(existingCam));
        when(inventoryRepo.findBySerialNumber("CAM-AI-001")).thenReturn(Optional.of(existingCam));

        var duplicateReq = new DeviceInventoryImportRequest(List.of(
                new DeviceInventoryImportRequest.Item(DeviceInventoryType.CAMERA, "CAM-AI-001", "Cam 2K", null),
                new DeviceInventoryImportRequest.Item(DeviceInventoryType.CAMERA, "CAM-AI-999", "Cam 2K", null),
                new DeviceInventoryImportRequest.Item(DeviceInventoryType.CAMERA, "cam-ai-999", "Cam 2K", null)));
        assertThatThrownBy(() -> service.importInventory(admin, duplicateReq))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("CAM-AI-001")
                .hasMessageContaining("cam-ai-999");

        byte[] xlsx = service.exportInventoryExcel(admin);
        assertThat(xlsx).isNotEmpty();
        String sheetXml = null;
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(xlsx))) {
            var entry = zis.getNextEntry();
            while (entry != null) {
                if ("xl/worksheets/sheet1.xml".equals(entry.getName())) {
                    sheetXml = new String(zis.readAllBytes(), StandardCharsets.UTF_8);
                    break;
                }
                entry = zis.getNextEntry();
            }
        }
        assertThat(sheetXml)
                .isNotNull()
                .contains("40000000-0000-0000-0000-000000000001")
                .contains("CAM-AI-001")
                .contains("16/12/2026 10:00:00");

        var secondCam = new DeviceInventory();
        secondCam.setId("40000000-0000-0000-0000-000000000002");
        secondCam.setDeviceType(DeviceInventoryType.CAMERA);
        secondCam.setSerialNumber("CAM-AI-022");
        secondCam.setModelName("CareNest Cam Pro 2K");
        when(inventoryRepo.findAllByOrderByDeviceTypeAscSerialNumberAsc())
                .thenReturn(List.of(existingCam, secondCam));
        byte[] filteredXlsx = service.exportInventoryExcel(admin, null, null, List.of("CAM-AI-022"));
        String filteredSheetXml = null;
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(filteredXlsx))) {
            var entry = zis.getNextEntry();
            while (entry != null) {
                if ("xl/worksheets/sheet1.xml".equals(entry.getName())) {
                    filteredSheetXml = new String(zis.readAllBytes(), StandardCharsets.UTF_8);
                    break;
                }
                entry = zis.getNextEntry();
            }
        }
        assertThat(filteredSheetXml)
                .isNotNull()
                .contains("CAM-AI-022")
                .contains("40000000-0000-0000-0000-000000000002")
                .doesNotContain("CAM-AI-001");

        var seqGen = new com.carenest.backend.entity.SequentialDeviceUuidGenerator();
        String first = seqGen.generateUuid(null).toString();
        String second = seqGen.generateUuid(null).toString();
        assertThat(first).startsWith("d0000000-0000-0000-0000-");
        assertThat(second).startsWith("d0000000-0000-0000-0000-");
        assertThat(second).isGreaterThan(first);
    }

    private CustomUserDetails actor(UserRole role) {
        return new CustomUserDetails(ACCOUNT, "test", role, true, false, null);
    }
}
