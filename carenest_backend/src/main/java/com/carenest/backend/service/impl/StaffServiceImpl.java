package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.CreateStaffRequest;
import com.carenest.backend.dto.request.DutyStatusRequest;
import com.carenest.backend.dto.request.UpdateStaffRequest;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.StaffResponse;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.enums.WorkShift;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.AdminRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.StaffService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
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

    /**
     * Lấy danh sách nhân viên trực (Monitoring Staff) có phân trang, hỗ trợ lọc theo ca mặc định và trạng thái đang trực.
     */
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
        return PageResponse.from(result.map(this::toResponse));
    }

    /**
     * Xem chi tiết hồ sơ nhân viên: Staff chỉ được xem chính mình, Manager và Admin được xem mọi nhân viên.
     */
    @Override
    public StaffResponse get(CustomUserDetails actor, String id) {
        boolean selfStaff = actor.role() == UserRole.STAFF && actor.id().equals(id);
        boolean managerOrAdmin = actor.role() == UserRole.MANAGER || actor.role() == UserRole.ADMIN;
        if (!selfStaff && !managerOrAdmin) {
            throw new ForbiddenException();
        }
        return repository.findById(id).map(this::toResponse).orElseThrow(ResourceNotFoundException::new);
    }

    /**
     * Tạo mới tài khoản và hồ sơ Monitoring Staff bằng SĐT kèm thông tin nghiệp vụ giám sát & ứng biến sự cố
     * (kiểm tra trùng SĐT & mã nhân viên, mã hóa mật khẩu bằng BCrypt).
     */
    @Override
    @Transactional
    public StaffResponse create(CustomUserDetails actor, CreateStaffRequest request) {
        String phone = request.phone().trim();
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
        staff.setBackupPhone(normalizeOptional(request.backupPhone()));
        staff.setWorkShift(request.workShift());
        staff.setMonitoringZone(normalizeOrDefault(request.monitoringZone(), "Cụm Camera AI Trung tâm"));
        staff.setEmergencySkills(normalizeOrDefault(request.emergencySkills(), "Giám sát Camera AI, Xử lý SOS, Điều phối 115"));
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

    /**
     * Cập nhật thông tin hồ sơ nhân viên (họ tên, SĐT, ca ưu tiên và các trường nghiệp vụ giám sát/ứng biến)
     * kèm kiểm tra chống trùng SĐT và mã nhân viên với tài khoản khác.
     */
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
            staff.setMonitoringZone(normalizeOrDefault(request.monitoringZone(), "Cụm Camera AI Trung tâm"));
        }
        if (request.emergencySkills() != null) {
            staff.setEmergencySkills(normalizeOrDefault(request.emergencySkills(), "Giám sát Camera AI, Xử lý SOS, Điều phối 115"));
        }
        if (request.maxConcurrentElders() != null) {
            staff.setMaxConcurrentElders(request.maxConcurrentElders());
        }
        if (request.dispatchNotes() != null) {
            staff.setDispatchNotes(normalizeOptional(request.dispatchNotes()));
        }
        return toResponse(repository.save(staff));
    }

    /**
     * Bật/tắt trạng thái đang trực (Online/Offline); từ chối (409) nếu tài khoản nhân viên đang bị khóa.
     */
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

    /**
     * Chuyển đổi trạng thái tài khoản giữa ACTIVE và LOCKED; khi khóa sẽ tự động tắt trạng thái đang trực.
     */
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

    /**
     * Chuyển đổi entity Staff sang DTO StaffResponse (loại bỏ passwordHash nhạy cảm).
     */
    private StaffResponse toResponse(Staff entity) {
        String code = entity.getStaffCode();
        if (code == null || code.isBlank()) {
            String raw = entity.getId() != null ? entity.getId().replace("-", "") : "0000";
            code = "STF-" + raw.substring(0, Math.min(4, raw.length())).toUpperCase();
        }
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
                entity.getCreatedAt());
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
