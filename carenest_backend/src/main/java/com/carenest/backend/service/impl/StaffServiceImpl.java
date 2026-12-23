package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.AssignStaffEldersRequest;
import com.carenest.backend.dto.request.CreateStaffRequest;
import com.carenest.backend.dto.request.DutyStatusRequest;
import com.carenest.backend.dto.request.UpdateStaffRequest;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.StaffResponse;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.Manager;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.entity.StaffAttendanceLog;
import com.carenest.backend.entity.StaffElderAssignment;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.enums.WorkShift;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.AdminRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.ManagerRepository;
import com.carenest.backend.repository.StaffAttendanceLogRepository;
import com.carenest.backend.repository.StaffElderAssignmentRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.StaffService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StaffServiceImpl implements StaffService {
    private static final String DEFAULT_TEMP_PASSWORD = "ChangeMe@123";

    private final StaffRepository repository;
    private final AdminRepository admins;
    private final PasswordEncoder passwordEncoder;

    @Autowired(required = false)
    private StaffAttendanceLogRepository attendanceLogs;

    @Autowired(required = false)
    private StaffElderAssignmentRepository staffElderAssignments;

    @Autowired(required = false)
    private ElderRepository elders;

    @Autowired(required = false)
    private ManagerRepository managers;

    /** Lấy danh sách Staff trực ca có lọc theo ca làm việc và trạng thái Online/Offline. */
    @Override
    public PageResponse<StaffResponse> list(WorkShift workShift, Boolean onlineOnly, int page, int size) {
        var pageRequest = ApiPage.of(page, size);
        Page<Staff> result;
        if (workShift != null && onlineOnly != null) {
            result = repository.findByWorkShiftAndIsOnlineOnDuty(workShift, onlineOnly, pageRequest);
        } else if (workShift != null) {
            result = repository.findByWorkShift(workShift, pageRequest);
        } else if (onlineOnly != null) {
            result = repository.findByIsOnlineOnDuty(onlineOnly, pageRequest);
        } else {
            result = repository.findAll(pageRequest);
        }
        List<String> staffIds = result.getContent().stream()
                .map(Staff::getId)
                .filter(id -> id != null && !id.isBlank())
                .toList();
        Map<String, List<String>> elderIdsByStaff = new HashMap<>();
        if (staffElderAssignments != null && !staffIds.isEmpty()) {
            for (Object[] pair : staffElderAssignments.findStaffAndElderIdsByStaffIds(staffIds)) {
                String sid = (String) pair[0];
                String eid = (String) pair[1];
                elderIdsByStaff.computeIfAbsent(sid, k -> new ArrayList<>()).add(eid);
            }
        }
        Map<String, StaffAttendanceLog> latestLogByStaff = new HashMap<>();
        if (attendanceLogs != null && !staffIds.isEmpty()) {
            for (StaffAttendanceLog log : attendanceLogs.findByStaffIdInOrderByCheckInAtDesc(staffIds)) {
                String sid = log.getStaff() != null ? log.getStaff().getId() : null;
                if (sid != null) {
                    latestLogByStaff.putIfAbsent(sid, log);
                }
            }
        }
        return PageResponse.from(result.map(s -> toResponse(
                s,
                elderIdsByStaff.getOrDefault(s.getId(), List.of()),
                latestLogByStaff.get(s.getId()))));
    }

    @Override
    public StaffResponse get(CustomUserDetails actor, String id) {
        boolean selfStaff = actor.role() == UserRole.STAFF && actor.id().equals(id);
        boolean managerOrAdmin = actor.role() == UserRole.MANAGER || actor.role() == UserRole.ADMIN;
        if (!selfStaff && !managerOrAdmin) {
            throw new ForbiddenException();
        }
        return repository.findById(id).map(this::toResponse).orElseThrow(ResourceNotFoundException::new);
    }

    /** Tạo mới tài khoản Staff trực ca: kiểm tra trùng SĐT/mã STF và mã hóa mật khẩu BCrypt. */
    @Override
    @Transactional
    public StaffResponse create(CustomUserDetails actor, CreateStaffRequest request) {
        String phone = request.phone().trim();
        String backupPhone = normalizeOptional(request.backupPhone());
        if (backupPhone != null && phone.equals(backupPhone)) {
            throw new com.carenest.backend.exception.BadRequestException("Backup phone must be different from the login phone");
        }
        if (repository.existsByPhone(phone)) {
            throw new ConflictException("Phone " + phone + " is already in use");
        }

        String staffCode = normalizeStaffCode(request.staffCode());
        if (staffCode == null) {
            staffCode = generateStaffCode();
        } else if (repository.existsByStaffCode(staffCode)) {
            throw new ConflictException("Staff code " + staffCode + " is already in use");
        }

        Staff staff = new Staff();
        staff.setStaffCode(staffCode);
        staff.setFullName(request.fullName().trim());
        staff.setPhone(phone);
        staff.setBackupPhone(backupPhone);
        staff.setWorkShift(request.workShift());
        staff.setMonitoringZone(normalizeOrDefault(request.monitoringZone(), "Trung tâm Giám sát Smartwatch AI"));
        staff.setEmergencySkills(normalizeOrDefault(request.emergencySkills(), "Giám sát Smartwatch AI, Xử lý SOS, Điều phối 115"));
        staff.setMaxConcurrentElders(request.maxConcurrentElders() != null ? request.maxConcurrentElders() : 10);
        staff.setDispatchNotes(normalizeOptional(request.dispatchNotes()));
        staff.setIsOnlineOnDuty(false);
        staff.setAccountStatus(AccountStatus.ACTIVE);
        String rawPassword = (request.password() == null || request.password().isBlank())
                ? DEFAULT_TEMP_PASSWORD : request.password();
        staff.setPasswordHash(passwordEncoder.encode(rawPassword));
        if (actor != null && actor.role() == UserRole.ADMIN) {
            admins.findById(actor.id()).ifPresent(staff::setCreatedByAdmin);
        }
        return toResponse(repository.save(staff));
    }

    @Override
    @Transactional
    public StaffResponse update(String id, UpdateStaffRequest request) {
        Staff staff = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
        String phone = request.phone().trim();

        if (repository.existsByPhoneAndIdNot(phone, id)) {
            throw new ConflictException("Phone " + phone + " is already in use");
        }

        String requestedCode = normalizeStaffCode(request.staffCode());
        if (requestedCode != null) {
            if (repository.existsByStaffCodeAndIdNot(requestedCode, id)) {
                throw new ConflictException("Staff code " + requestedCode + " is already in use");
            }
            staff.setStaffCode(requestedCode);
        }

        staff.setFullName(request.fullName().trim());
        staff.setPhone(phone);
        staff.setBackupPhone(normalizeOptional(request.backupPhone()));
        staff.setWorkShift(request.workShift());
        if (request.monitoringZone() != null) {
            staff.setMonitoringZone(normalizeOrDefault(request.monitoringZone(), "Trung tâm Giám sát Smartwatch AI"));
        }
        if (request.emergencySkills() != null) {
            staff.setEmergencySkills(normalizeOrDefault(request.emergencySkills(), "Giám sát Smartwatch AI, Xử lý SOS, Điều phối 115"));
        }
        if (request.maxConcurrentElders() != null) {
            staff.setMaxConcurrentElders(request.maxConcurrentElders());
        }
        if (request.dispatchNotes() != null) {
            staff.setDispatchNotes(normalizeOptional(request.dispatchNotes()));
        }
        return toResponse(repository.save(staff));
    }

    /** Bật/tắt trạng thái đang trực (ONLINE / OFFLINE) của nhân viên trực ca. */
    @Override
    @Transactional
    public StaffResponse updateDutyStatus(String id, DutyStatusRequest request) {
        Staff staff = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
        if (Boolean.TRUE.equals(request.isOnlineOnDuty()) && staff.getAccountStatus() == AccountStatus.LOCKED) {
            throw new ConflictException("Cannot mark a locked staff account as online on duty");
        }
        staff.setIsOnlineOnDuty(request.isOnlineOnDuty());
        return toResponse(repository.save(staff));
    }

    /** Khóa hoặc mở khóa tài khoản nhân viên trực ca (ACTIVE <-> LOCKED). */
    @Override
    @Transactional
    public StaffResponse toggleAccountStatus(String id) {
        Staff staff = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
        AccountStatus next = staff.getAccountStatus() == AccountStatus.ACTIVE
                ? AccountStatus.LOCKED : AccountStatus.ACTIVE;
        staff.setAccountStatus(next);
        if (next == AccountStatus.LOCKED) {
            staff.setIsOnlineOnDuty(false);
        }
        return toResponse(repository.save(staff));
    }

    /** Lấy danh sách ID hộ người cao tuổi đã được phân công giám sát cho một Staff. */
    @Override
    public List<String> getAssignedElderIds(CustomUserDetails actor, String staffId) {
        boolean selfStaff = actor != null && actor.role() == UserRole.STAFF && actor.id().equals(staffId);
        boolean managerOrAdmin = actor != null && (actor.role() == UserRole.MANAGER || actor.role() == UserRole.ADMIN);
        if (!selfStaff && !managerOrAdmin) {
            throw new ForbiddenException();
        }
        repository.findById(staffId).orElseThrow(ResourceNotFoundException::new);
        return resolveAssignedElderIds(staffId);
    }

    /** Bước 1: Manager phân công danh sách hộ người cao tuổi cần giám sát cho Staff trước khi xếp lịch trực ca. */
    @Override
    @Transactional
    public StaffResponse assignElders(CustomUserDetails actor, String staffId, AssignStaffEldersRequest request) {
        Staff staff = repository.findById(staffId).orElseThrow(ResourceNotFoundException::new);
        if (staff.getAccountStatus() == AccountStatus.LOCKED) {
            throw new ConflictException("Nhân viên " + staff.getFullName() + " đang bị khóa tài khoản, không thể phân công hộ.");
        }

        Set<String> uniqueElderIds = new LinkedHashSet<>(request.elderIds() == null ? List.of() : request.elderIds());
        int limit = staff.getMaxConcurrentElders() != null ? staff.getMaxConcurrentElders() : 10;
        if (uniqueElderIds.size() > limit) {
            throw new ConflictException("Vượt hạn mức giám sát của " + staff.getFullName()
                    + " (tối đa " + limit + " hộ, đang chọn " + uniqueElderIds.size() + " hộ).");
        }

        if (staffElderAssignments != null && !uniqueElderIds.isEmpty()) {
            Map<String, Integer> otherStaffCountByElder = new HashMap<>();
            for (Staff otherStaff : repository.findAll()) {
                if (staffId.equals(otherStaff.getId())) continue;
                for (String elderId : staffElderAssignments.findElderIdsByStaffId(otherStaff.getId())) {
                    if (uniqueElderIds.contains(elderId)) {
                        otherStaffCountByElder.merge(elderId, 1, Integer::sum);
                    }
                }
            }
            if (otherStaffCountByElder.values().stream().anyMatch(count -> count >= 2)) {
                throw new ConflictException("Mỗi hộ gia đình chỉ được phân công tối đa 2 Staff giám sát. Một hoặc nhiều hộ đã đủ 2 Staff.");
            }
        }

        List<Elder> targetElders = uniqueElderIds.stream()
                .map(eid -> elders.findById(eid).orElseThrow(ResourceNotFoundException::new))
                .toList();

        Manager assignedBy = (actor != null && actor.role() == UserRole.MANAGER && managers != null)
                ? managers.findById(actor.id()).orElse(null)
                : null;

        if (staffElderAssignments != null) {
            staffElderAssignments.deleteByStaffId(staffId);
            staffElderAssignments.flush();
            if (elders != null) {
                for (Elder previouslyAssigned : elders.findByAssignedStaff_Id(staffId)) {
                    if (!uniqueElderIds.contains(previouslyAssigned.getId())) {
                        previouslyAssigned.setAssignedStaff(null);
                        elders.save(previouslyAssigned);
                    }
                }
            }
            String note = normalizeOptional(request.note());
            for (Elder elder : targetElders) {
                StaffElderAssignment row = new StaffElderAssignment();
                row.setStaff(staff);
                row.setElder(elder);
                row.setAssignedByManager(assignedBy);
                row.setNote(note);
                staffElderAssignments.save(row);
                if (elder.getAssignedStaff() == null) {
                    elder.setAssignedStaff(staff);
                    elders.save(elder);
                }
            }
        }
        return toResponse(staff, List.copyOf(uniqueElderIds), resolveLatestLog(staff.getId()));
    }

    private List<String> resolveAssignedElderIds(String staffId) {
        if (staffElderAssignments == null || staffId == null) {
            return List.of();
        }
        return staffElderAssignments.findElderIdsByStaffId(staffId);
    }

    private StaffAttendanceLog resolveLatestLog(String staffId) {
        if (attendanceLogs == null || staffId == null) {
            return null;
        }
        return attendanceLogs.findFirstByStaff_IdOrderByCheckInAtDesc(staffId).orElse(null);
    }

    private StaffResponse toResponse(Staff entity) {
        return toResponse(entity, resolveAssignedElderIds(entity.getId()), resolveLatestLog(entity.getId()));
    }

    private StaffResponse toResponse(Staff entity, List<String> assignedElderIds, StaffAttendanceLog latestLog) {
        String code = entity.getStaffCode();
        if (code == null || code.isBlank()) {
            String raw = entity.getId() != null ? entity.getId().replace("-", "") : "0000";
            code = "STF-" + raw.substring(0, Math.min(4, raw.length())).toUpperCase();
        }
        LocalDateTime lastCheckInAt = latestLog != null ? latestLog.getCheckInAt() : null;
        LocalDateTime lastCheckOutAt = latestLog != null ? latestLog.getCheckOutAt() : null;
        return new StaffResponse(
                entity.getId(),
                code,
                entity.getFullName(),
                entity.getPhone(),
                entity.getBackupPhone(),
                entity.getWorkShift(),
                entity.getMonitoringZone(),
                entity.getEmergencySkills(),
                entity.getMaxConcurrentElders() != null ? entity.getMaxConcurrentElders() : 10,
                entity.getDispatchNotes(),
                entity.getIsOnlineOnDuty(),
                entity.getAccountStatus(),
                entity.getCreatedAt(),
                lastCheckInAt,
                lastCheckOutAt,
                assignedElderIds != null ? assignedElderIds : List.of());
    }

    private String normalizeStaffCode(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return raw.trim().toUpperCase();
    }

    private String generateStaffCode() {
        return "STF-" + UUID.randomUUID().toString().replace("-", "").substring(0, 4).toUpperCase();
    }

    private String normalizeOptional(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return raw.trim();
    }

    private String normalizeOrDefault(String raw, String fallback) {
        return (raw == null || raw.isBlank()) ? fallback : raw.trim();
    }
}
