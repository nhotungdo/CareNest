package com.carenest.backend;

import com.carenest.backend.controller.OperationalReportController;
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
import org.springframework.jdbc.core.JdbcTemplate;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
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

    @Test
    @SuppressWarnings("unchecked")
    void operationalReportComputesAverageStarsFromFeedbackAndJobReviews() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(anyString(), eq(Long.class))).thenReturn(1L);
        when(jdbc.queryForObject(anyString(), eq(Integer.class))).thenReturn(0);
        when(jdbc.queryForObject(anyString(), eq(Double.class))).thenReturn(0.0);
        when(jdbc.queryForList(anyString(), eq(String.class)))
                .thenReturn(List.of("Đánh giá 5/5 sao (Chu đáo)", "Góp ý chung không kèm sao"));
        when(jdbc.queryForList(anyString(), eq(Integer.class)))
                .thenReturn(List.of(4));
        when(jdbc.queryForList(anyString())).thenReturn(List.of());

        OperationalReportController controller = new OperationalReportController(jdbc);
        var response = controller.getOperationalReport(30, null, null);
        var body = response.data();
        assertThat(body).isNotNull();
        var services = (java.util.Map<String, Object>) body.get("services");
        assertThat(services.get("avgRating")).isEqualTo(4.5);
        assertThat(services.get("feedbackCount")).isEqualTo(2);
    }

    @Test
    void managerCanImportDevicesAndCannotAssignSameDeviceToTwoElders() {
        var inventoryRepo = mock(DeviceInventoryRepository.class);
        var elders = mock(ElderRepository.class);
        var cameras = mock(CameraRepository.class);
        var watches = mock(SmartwatchRepository.class);
        var policy = mock(PackagePolicyAndRevenueService.class);
        var service = new DevicePackageServiceImpl(
                inventoryRepo, elders, cameras, watches, new UserDataAccess(elders), policy);
        var manager = actor(UserRole.MANAGER);

        var elder1 = new Elder();
        elder1.setId(ELDER);
        elder1.setFullName("Ông A");

        when(inventoryRepo.findAllByOrderByDeviceTypeAscSerialNumberAsc()).thenReturn(List.of());
        when(inventoryRepo.save(any())).thenAnswer(inv -> {
            DeviceInventory d = inv.getArgument(0);
            if (d.getId() == null) d.setId("d0000000-0000-0000-0000-000000000001");
            return d;
        });

        var req = new DeviceInventoryImportRequest(
                List.of(new DeviceInventoryImportRequest.Item(
                        DeviceInventoryType.CAMERA, "CAM-AI-021", "CareNest Cam Pro 2K", null)),
                12000000L,
                "Hóa đơn nhập lô 1");
        var imported = service.importInventory(manager, req);
        assertThat(imported.createdCount()).isEqualTo(1);
        verify(policy).createManagerTransaction(any(), any());

        var assignedCam = new DeviceInventory();
        assignedCam.setId("d0000000-0000-0000-0000-000000000002");
        assignedCam.setDeviceType(DeviceInventoryType.CAMERA);
        assignedCam.setSerialNumber("CAM-AI-024");
        assignedCam.setModelName("CareNest Cam Pro 2K");
        assignedCam.setInventoryStatus(com.carenest.backend.enums.DeviceInventoryStatus.ASSIGNED);
        assignedCam.setAssignedElder(elder1);

        when(inventoryRepo.findById("d0000000-0000-0000-0000-000000000002")).thenReturn(Optional.of(assignedCam));
        var secondElderId = "e0000000-0000-0000-0000-000000000099";
        var elder2 = new Elder();
        elder2.setId(secondElderId);
        elder2.setFullName("Bà B");
        when(elders.findById(secondElderId)).thenReturn(Optional.of(elder2));

        assertThat(com.carenest.backend.service.impl.DeviceInventoryExcelSupport.formatShortUserId(
                "e0000000-0000-0000-0000-000000000001")).isEqualTo("u001");
        assertThat(com.carenest.backend.service.impl.DeviceInventoryExcelSupport.formatShortUserId(secondElderId))
                .isEqualTo("u099");

        var upsertToSecond = new com.carenest.backend.dto.request.DeviceInventoryUpsertRequest(
                DeviceInventoryType.CAMERA,
                "CAM-AI-024",
                "CareNest Cam Pro 2K",
                com.carenest.backend.enums.DeviceInventoryStatus.ASSIGNED,
                "u099");
        assertThatThrownBy(() -> service.updateInventoryItem(
                manager, "d0000000-0000-0000-0000-000000000002", upsertToSecond))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("2 người");
    }

    @Test
    void deviceReturnInspectionEnforcesCompleteQuantityAndDeductsDamagePerPolicy() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        var elderRepo = mock(ElderRepository.class);
        var camRepo = mock(CameraRepository.class);
        var watchRepo = mock(SmartwatchRepository.class);
        var invRepo = mock(DeviceInventoryRepository.class);
        var policyService = mock(PackagePolicyAndRevenueService.class);

        var cfg = new PackagePolicyAndRevenueService.PolicyConfig(
                6_000_000L, 500_000L, 3, 70, 20, 400_000L,
                0, 5, 50, 150_000L, 100, LocalDateTime.now());
        when(policyService.getPolicy()).thenReturn(new PackagePolicyAndRevenueService.PolicyResponse(cfg, List.of()));

        var inspection = new com.carenest.backend.service.DeviceReturnInspectionService.ReturnInspectionView(
                "r0000000-0000-0000-0000-000000000001",
                "RMA-12345678",
                ELDER,
                "Ông BÙI VĂN H",
                ACCOUNT,
                "TRIAL_3M",
                "Gói Dùng thử 3 tháng",
                6_000_000L,
                1, 1, 2,
                1, 1, 2,
                false,
                "CAM-AI-002, WATCH-AI-011",
                "END_OF_CYCLE",
                3, "A", 0,
                70.0, 4_200_000L, 1_800_000L,
                0, 0L, 0L, 4_200_000L,
                "PENDING_INSPECTION",
                null,
                "tx-1",
                null, null, null, LocalDateTime.now());
        when(jdbc.query(anyString(), any(org.springframework.jdbc.core.RowMapper.class), any()))
                .thenReturn(List.of(inspection));

        var returnService = new com.carenest.backend.service.impl.DeviceReturnInspectionServiceImpl(
                jdbc, elderRepo, camRepo, watchRepo, invRepo, policyService);
        var manager = actor(UserRole.MANAGER);

        // Thiếu số lượng (chỉ nhận 1/2) -> không cho hoàn tiền ngay
        var incompleteReq = new com.carenest.backend.service.DeviceReturnInspectionService.InspectReturnRequest(
                1, 0, "EARLY_CANCEL", 3, "B", 0, "Thiếu đồng hồ", true);
        assertThatThrownBy(() -> returnService.inspectReturn(
                manager, "r0000000-0000-0000-0000-000000000001", incompleteReq))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("chưa đầy đủ");

        // Đủ số lượng (1 Cam + 1 Watch), bị hư hỏng nặng loại C (50% = 3.000.000) + thiếu 1 phụ kiện (150.000)
        // Tiền gốc 6.000.000 -> còn 70% = 4.200.000 - 3.000.000 - 150.000 = 1.050.000đ
        var damagedCompleteReq = new com.carenest.backend.service.DeviceReturnInspectionService.InspectReturnRequest(
                1, 1, "END_OF_CYCLE", 3, "C", 1, "Vỡ màn hình Watch, thiếu sạc", true);
        returnService.inspectReturn(manager, "r0000000-0000-0000-0000-000000000001", damagedCompleteReq);

        verify(jdbc).update(
                org.mockito.ArgumentMatchers.contains("UPDATE device_return_inspections"),
                eq(1), eq(1), eq(true), eq("END_OF_CYCLE"), eq(3), eq("C"), eq(1),
                eq(70.0), eq(4_200_000L), eq(1_800_000L), eq(50), eq(3_000_000L), eq(150_000L), eq(1_050_000L),
                eq("REFUNDED"), eq("Vỡ màn hình Watch, thiếu sạc"), any(), any(), eq(true), any(),
                eq("r0000000-0000-0000-0000-000000000001"));
    }

    @Test
    void listInspectionsComputesActiveCycleEndDateFromRegistrationDate() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        var elderRepo = mock(ElderRepository.class);
        var camRepo = mock(CameraRepository.class);
        var watchRepo = mock(SmartwatchRepository.class);
        var invRepo = mock(DeviceInventoryRepository.class);
        var policyService = mock(PackagePolicyAndRevenueService.class);

        var cfg = new PackagePolicyAndRevenueService.PolicyConfig(
                6_000_000L, 500_000L, 3, 70, 20, 400_000L,
                0, 5, 50, 150_000L, 100, LocalDateTime.now());
        when(policyService.getPolicy()).thenReturn(new PackagePolicyAndRevenueService.PolicyResponse(cfg, List.of()));

        var elder = new Elder();
        elder.setId(ELDER);
        elder.setFullName("Ông BÙI VĂN H");
        when(elderRepo.findById(ELDER)).thenReturn(Optional.of(elder));

        // Simulate 1 linked camera & 1 linked watch found via JdbcTemplate RowCallbackHandler
        org.mockito.Mockito.doAnswer(inv -> {
            String sql = inv.getArgument(0);
            org.springframework.jdbc.core.RowCallbackHandler handler = inv.getArgument(1);
            var rs = mock(java.sql.ResultSet.class);
            if (sql.contains("FROM cameras")) {
                when(rs.getString("elder_id")).thenReturn(ELDER);
                when(rs.getString("serial_number")).thenReturn("CAM-AI-002");
                handler.processRow(rs);
            } else if (sql.contains("FROM smartwatches")) {
                when(rs.getString("elder_id")).thenReturn(ELDER);
                when(rs.getString("serial_number")).thenReturn("WATCH-AI-011");
                handler.processRow(rs);
            }
            return null;
        }).when(jdbc).query(anyString(), any(org.springframework.jdbc.core.RowCallbackHandler.class));

        LocalDateTime registeredAt = LocalDateTime.now().minusDays(10);
        when(jdbc.query(
                org.mockito.ArgumentMatchers.contains("FROM financial_transactions"),
                any(org.springframework.jdbc.core.RowMapper.class),
                eq(ELDER)))
                .thenAnswer(inv -> {
                    org.springframework.jdbc.core.RowMapper<?> mapper = inv.getArgument(1);
                    var rs = mock(java.sql.ResultSet.class);
                    when(rs.getString("package_code")).thenReturn("TRIAL_3M");
                    when(rs.getString("title")).thenReturn("Gói Trải Nghiệm An Tâm 3 tháng");
                    when(rs.getTimestamp("created_at")).thenReturn(java.sql.Timestamp.valueOf(registeredAt));
                    return List.of(mapper.mapRow(rs, 0));
                });

        when(jdbc.query(anyString(), any(org.springframework.jdbc.core.RowMapper.class))).thenReturn(List.of());

        var returnService = new com.carenest.backend.service.impl.DeviceReturnInspectionServiceImpl(
                jdbc, elderRepo, camRepo, watchRepo, invRepo, policyService);
        var res = returnService.listInspections(actor(UserRole.MANAGER));

        assertThat(res.activeCycles()).hasSize(1);
        var cycle = res.activeCycles().getFirst();
        assertThat(cycle.elderId()).isEqualTo(ELDER);
        assertThat(cycle.cycleMonths()).isEqualTo(3);
        assertThat(cycle.registeredAt()).isEqualTo(registeredAt);
        assertThat(cycle.cycleEndAt()).isEqualTo(registeredAt.plusMonths(3));
        assertThat(cycle.expired()).isFalse();
        assertThat(cycle.daysRemaining()).isGreaterThan(70L);
    }

    private CustomUserDetails actor(UserRole role) {
        return new CustomUserDetails(ACCOUNT, "test", role, true, false, null);
    }
}
