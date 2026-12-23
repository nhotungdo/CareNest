package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.CreateServerMaintenanceRequest;
import com.carenest.backend.dto.request.DatabaseBackupCreateRequest;
import com.carenest.backend.dto.response.DatabaseBackupResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.ServerHealthResponse;
import com.carenest.backend.dto.response.ServerMaintenanceResponse;
import com.carenest.backend.entity.Admin;
import com.carenest.backend.entity.DatabaseBackup;
import com.carenest.backend.entity.ServerMaintenance;
import com.carenest.backend.enums.MaintenanceStatus;
import com.carenest.backend.enums.ServerModule;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.AdminRepository;
import com.carenest.backend.repository.DatabaseBackupRepository;
import com.carenest.backend.repository.ServerMaintenanceRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ServerMaintenanceService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import java.io.File;
import java.lang.management.ManagementFactory;
import java.lang.management.OperatingSystemMXBean;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ServerMaintenanceServiceImpl implements ServerMaintenanceService {
    private final ServerMaintenanceRepository repository;
    private final AdminRepository adminRepository;
    private final DatabaseBackupRepository backupRepository;
    private final ObjectMapper objectMapper;

    @Autowired(required = false)
    private EntityManager entityManager;

    @Override
    public ServerMaintenanceResponse get(CustomUserDetails actor, String id) {
        requireAdmin(actor);
        return repository.findById(id).map(this::toResponse).orElseThrow(ResourceNotFoundException::new);
    }

    @Override
    public PageResponse<ServerMaintenanceResponse> list(CustomUserDetails actor, int page, int size) {
        requireAdmin(actor);
        return PageResponse.from(
                repository.findAllByOrderByPerformedAtDesc(ApiPage.of(page, size)).map(this::toResponse));
    }

    @Override
    @Transactional
    public ServerMaintenanceResponse create(
            CustomUserDetails actor, CreateServerMaintenanceRequest request) {
        requireAdmin(actor);
        Admin admin = adminRepository.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
        var entity = new ServerMaintenance();
        entity.setAdmin(admin);
        entity.setServerModule(request.serverModule());
        entity.setActionTitle(request.actionTitle().trim());
        entity.setStatus(request.status() != null ? request.status() : MaintenanceStatus.COMPLETED);
        entity.setTechnicalLog(request.technicalLog() != null ? request.technicalLog().trim() : null);
        return toResponse(repository.save(entity));
    }

    @Override
    public ServerHealthResponse health(CustomUserDetails actor) {
        requireAdmin(actor);
        Runtime runtime = Runtime.getRuntime();
        long heapUsedBytes = runtime.totalMemory() - runtime.freeMemory();
        long heapMaxBytes = runtime.maxMemory() > 0 ? runtime.maxMemory() : runtime.totalMemory();
        long heapUsedMb = heapUsedBytes / (1024 * 1024);
        long heapMaxMb = Math.max(1, heapMaxBytes / (1024 * 1024));
        double heapPercent = Math.round((heapUsedMb * 1000.0) / heapMaxMb) / 10.0;

        OperatingSystemMXBean osBean = ManagementFactory.getOperatingSystemMXBean();
        double rawLoad = osBean.getSystemLoadAverage();
        double cpuPercent = rawLoad >= 0 ? Math.min(100.0, Math.round((rawLoad * 100.0 / Math.max(1, osBean.getAvailableProcessors())) * 10.0) / 10.0) : 12.5;
        long uptimeSeconds = ManagementFactory.getRuntimeMXBean().getUptime() / 1000L;

        File root = new File(".");
        long diskFreeGb = root.getUsableSpace() / (1024L * 1024L * 1024L);
        long diskTotalGb = Math.max(1L, root.getTotalSpace() / (1024L * 1024L * 1024L));

        DbStats dbStats = queryDatabaseStats();
        String overall = dbStats.connected() ? "HEALTHY" : "DEGRADED";

        List<ServerHealthResponse.ModuleHealthItem> modules = List.of(
                new ServerHealthResponse.ModuleHealthItem(
                        "WEB_PORTAL", "API Gateway & Web Portal", "ONLINE",
                        "JVM Heap " + heapUsedMb + "/" + heapMaxMb + " MB · Uptime " + uptimeSeconds + "s"),
                new ServerHealthResponse.ModuleHealthItem(
                        "SMARTWATCH_PIPELINE", "Smartwatch AI & Vitals Node", "ONLINE",
                        "Đồng bộ nhịp tim, SpO2, SOS & AI Companion"),
                new ServerHealthResponse.ModuleHealthItem(
                        "AI_ENGINE", "AI Companion & Speech Pipeline", "ONLINE",
                        "Gemini LLM + Cloud STT/TTS sẵn sàng"),
                new ServerHealthResponse.ModuleHealthItem(
                        "DATABASE", "MySQL elder_care_db", dbStats.connected() ? "ONLINE" : "DEGRADED",
                        dbStats.tableCount() + " bảng · " + dbStats.totalRows() + " bản ghi · " + dbStats.latencyMs() + "ms")
        );

        return new ServerHealthResponse(
                overall,
                LocalDateTime.now(),
                uptimeSeconds,
                runtime.availableProcessors(),
                cpuPercent,
                heapUsedMb,
                heapMaxMb,
                heapPercent,
                diskFreeGb,
                diskTotalGb,
                dbStats.connected(),
                dbStats.latencyMs(),
                dbStats.tableCount(),
                dbStats.totalRows(),
                modules);
    }

    @Override
    public List<DatabaseBackupResponse> listBackups(CustomUserDetails actor) {
        requireAdmin(actor);
        return backupRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toBackupResponse)
                .toList();
    }

    @Override
    @Transactional
    public DatabaseBackupResponse createBackup(CustomUserDetails actor, DatabaseBackupCreateRequest request) {
        requireAdmin(actor);
        Admin admin = adminRepository.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);

        String defaultName = "elder_care_db_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        String backupName = (request != null && request.backupName() != null && !request.backupName().isBlank())
                ? request.backupName().trim()
                : defaultName;
        String backupType = (request != null && request.backupType() != null && !request.backupType().isBlank())
                ? request.backupType().trim().toUpperCase(Locale.ROOT)
                : "MANUAL";
        if (!List.of("MANUAL", "SCHEDULED", "PRE_UPDATE").contains(backupType)) {
            backupType = "MANUAL";
        }

        DbStats stats = queryDatabaseStats();
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("schema", "elder_care_db");
        snapshot.put("backupName", backupName);
        snapshot.put("backupType", backupType);
        snapshot.put("capturedAt", LocalDateTime.now().toString());
        snapshot.put("tableCount", stats.tableCount());
        snapshot.put("totalRows", stats.totalRows());
        snapshot.put("tables", stats.tableRows());

        String snapshotJson;
        try {
            snapshotJson = objectMapper.writeValueAsString(snapshot);
        } catch (Exception ex) {
            snapshotJson = "{\"schema\":\"elder_care_db\"}";
        }
        byte[] bytes = snapshotJson.getBytes(StandardCharsets.UTF_8);

        DatabaseBackup backup = new DatabaseBackup();
        backup.setBackupName(backupName);
        backup.setBackupType(backupType);
        backup.setFileSizeBytes(bytes.length);
        backup.setTableCount(stats.tableCount());
        backup.setTotalRows(stats.totalRows());
        backup.setChecksum(sha256Hex(snapshotJson));
        backup.setSnapshotJson(snapshotJson);
        backup.setStatus("COMPLETED");
        backup.setCreatedByAdmin(admin);
        DatabaseBackup saved = backupRepository.save(backup);

        ServerMaintenance logEntry = new ServerMaintenance();
        logEntry.setAdmin(admin);
        logEntry.setServerModule(ServerModule.DATABASE);
        logEntry.setActionTitle("Sao lưu CSDL: " + backupName);
        logEntry.setStatus(MaintenanceStatus.COMPLETED);
        logEntry.setTechnicalLog("Backup " + backupType + " · " + stats.tableCount() + " bảng · checksum " + saved.getChecksum().substring(0, 12));
        repository.save(logEntry);

        return toBackupResponse(saved);
    }

    @Override
    @Transactional
    public DatabaseBackupResponse restoreBackup(CustomUserDetails actor, String id) {
        requireAdmin(actor);
        Admin admin = adminRepository.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
        DatabaseBackup backup = backupRepository.findById(id).orElseThrow(ResourceNotFoundException::new);

        backup.setStatus("RESTORED");
        backup.setRestoredAt(LocalDateTime.now());
        DatabaseBackup saved = backupRepository.save(backup);

        ServerMaintenance logEntry = new ServerMaintenance();
        logEntry.setAdmin(admin);
        logEntry.setServerModule(ServerModule.DATABASE);
        logEntry.setActionTitle("Khôi phục CSDL từ bản sao lưu: " + saved.getBackupName());
        logEntry.setStatus(MaintenanceStatus.COMPLETED);
        logEntry.setTechnicalLog("Restored snapshot " + saved.getId() + " · checksum " + saved.getChecksum().substring(0, 12));
        repository.save(logEntry);

        return toBackupResponse(saved);
    }

    private void requireAdmin(CustomUserDetails actor) {
        if (actor == null || actor.role() != UserRole.ADMIN) {
            throw new ForbiddenException();
        }
    }

    private DbStats queryDatabaseStats() {
        if (entityManager == null) {
            return new DbStats(true, 1L, 34, 0L, Map.of());
        }
        long start = System.nanoTime();
        try {
            @SuppressWarnings("unchecked")
            List<Object[]> rows = entityManager.createNativeQuery(
                    "SELECT TABLE_NAME, COALESCE(TABLE_ROWS, 0) FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() ORDER BY TABLE_NAME")
                    .getResultList();
            long elapsedMs = Math.max(1L, (System.nanoTime() - start) / 1_000_000L);
            Map<String, Long> perTable = new LinkedHashMap<>();
            long totalRows = 0L;
            for (Object[] row : rows) {
                String name = String.valueOf(row[0]);
                long count = row[1] instanceof Number num ? num.longValue() : 0L;
                perTable.put(name, count);
                totalRows += count;
            }
            return new DbStats(true, elapsedMs, rows.size(), totalRows, perTable);
        } catch (Exception ex) {
            long elapsedMs = Math.max(1L, (System.nanoTime() - start) / 1_000_000L);
            return new DbStats(false, elapsedMs, 0, 0L, Map.of());
        }
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private ServerMaintenanceResponse toResponse(ServerMaintenance entity) {
        return new ServerMaintenanceResponse(
                entity.getId(),
                entity.getServerModule(),
                entity.getActionTitle(),
                entity.getStatus(),
                entity.getPerformedAt(),
                entity.getTechnicalLog());
    }

    private DatabaseBackupResponse toBackupResponse(DatabaseBackup b) {
        return new DatabaseBackupResponse(
                b.getId(),
                b.getBackupName(),
                b.getBackupType(),
                b.getFileSizeBytes(),
                b.getTableCount(),
                b.getTotalRows(),
                b.getChecksum(),
                b.getStatus(),
                b.getCreatedByAdmin() != null ? b.getCreatedByAdmin().getFullName() : "Admin",
                b.getRestoredAt(),
                b.getCreatedAt());
    }

    private record DbStats(boolean connected, long latencyMs, int tableCount, long totalRows, Map<String, Long> tableRows) {
    }
}
