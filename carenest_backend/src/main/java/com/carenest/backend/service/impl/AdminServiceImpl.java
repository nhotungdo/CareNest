package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.AdminAccountStatusRequest;
import com.carenest.backend.dto.request.AdminCreateAccountRequest;
import com.carenest.backend.dto.request.AdminUpdateAccountRequest;
import com.carenest.backend.dto.request.ApiKeyCreateRequest;
import com.carenest.backend.dto.request.ApiKeyRotateRequest;
import com.carenest.backend.dto.request.SystemUpdateCreateRequest;
import com.carenest.backend.dto.request.UpdateRolePermissionRequest;
import com.carenest.backend.dto.request.WebsiteSettingRequest;
import com.carenest.backend.dto.response.AdminAccountResponse;
import com.carenest.backend.dto.response.AdminResponse;
import com.carenest.backend.dto.response.ApiKeyResponse;
import com.carenest.backend.dto.response.ApiKeyRuntimeStatusResponse;
import com.carenest.backend.dto.response.PagePermissionItemResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.RolePermissionMatrixResponse;
import com.carenest.backend.dto.response.SystemAuditLogResponse;
import com.carenest.backend.dto.response.SystemUpdateResponse;
import com.carenest.backend.dto.response.WebsiteSettingResponse;
import com.carenest.backend.entity.Admin;
import com.carenest.backend.entity.ApiKey;
import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Manager;
import com.carenest.backend.entity.Permission;
import com.carenest.backend.entity.RolePermission;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.entity.SystemAuditLog;
import com.carenest.backend.entity.SystemUpdate;
import com.carenest.backend.entity.WebsiteSetting;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.AdminStatus;
import com.carenest.backend.enums.Gender;
import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.enums.WorkShift;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.integration.ManagedApiKeyResolver;
import com.carenest.backend.integration.gemini.GeminiClient;
import com.carenest.backend.integration.googlecloud.GoogleCloudSpeechClient;
import com.carenest.backend.repository.AdminRepository;
import com.carenest.backend.repository.ApiKeyRepository;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.EmergencyAlertRepository;
import com.carenest.backend.repository.EmergencyDispatchLogRepository;
import com.carenest.backend.repository.FamilyMemberRepository;
import com.carenest.backend.repository.ManagerRepository;
import com.carenest.backend.repository.MonitoringShiftRepository;
import com.carenest.backend.repository.PermissionRepository;
import com.carenest.backend.repository.ProblemSolvingRepository;
import com.carenest.backend.repository.RolePermissionRepository;
import com.carenest.backend.repository.ServiceRequestRepository;
import com.carenest.backend.repository.ShiftHandoverRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.repository.SystemAuditLogRepository;
import com.carenest.backend.repository.SystemUpdateRepository;
import com.carenest.backend.repository.WebsiteSettingRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.VietnameseNameValidator;
import com.carenest.backend.service.AdminService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminServiceImpl implements AdminService {
    private static final Pattern PHONE_PATTERN = Pattern.compile("^0\\d{9}$");
    private static final String ARCHIVED_PROMOTED_NOTE = "[CHUYỂN VAI TRÒ SANG MANAGER]";
    private static final List<UserRole> MATRIX_ROLES = List.of(
            UserRole.MANAGER,
            UserRole.STAFF,
            UserRole.ADMIN,
            UserRole.FAMILY_MEMBER,
            UserRole.CAREGIVER);

    private static final List<PagePermissionItemResponse> DEFAULT_MANAGER_PAGES = List.of(
            new PagePermissionItemResponse("MANAGER_ELDERS", UserRole.MANAGER, "/manager/elders",
                    "Người cao tuổi & SĐT Khẩn",
                    "Quản lý, tạo mới & chỉnh sửa tài khoản/hồ sơ Người cao tuổi và Liên hệ khẩn cấp (UC-05)", 1),
            new PagePermissionItemResponse("MANAGER_STAFFS", UserRole.MANAGER, "/manager/staffs",
                    "Quản lý Staff", "Quản lý hồ sơ Monitoring Staff trực Camera AI (UC-37)", 2),
            new PagePermissionItemResponse("MANAGER_SHIFTS", UserRole.MANAGER, "/manager/shifts",
                    "Lịch ca trực", "Lập lịch và điều phối ca trực 3 ca Sáng/Chiều/Đêm (UC-37)", 3),
            new PagePermissionItemResponse("MANAGER_TEMPLATES", UserRole.MANAGER, "/manager/templates",
                    "Mẫu câu hỏi xác minh", "Quản lý bộ câu hỏi xác minh giọng nói AI trên Đồng hồ", 4),
            new PagePermissionItemResponse("MANAGER_APPROVALS", UserRole.MANAGER, "/manager/approvals",
                    "Phê duyệt hồ sơ", "Xét duyệt hồ sơ tuyển dụng Người chăm sóc (UC-07)", 5),
            new PagePermissionItemResponse("MANAGER_ASSIGNMENTS", UserRole.MANAGER, "/manager/assignments",
                    "Phân công công việc", "Theo dõi Staff theo ca và phân công yêu cầu dịch vụ Người chăm sóc", 6),
            new PagePermissionItemResponse("MANAGER_DEVICES", UserRole.MANAGER, "/manager/devices",
                    "Quản lý thiết bị", "Liên kết & quản lý Camera AI và Smartwatch theo hồ sơ Người cao tuổi (UC-08)", 7),
            new PagePermissionItemResponse("MANAGER_THRESHOLDS", UserRole.MANAGER, "/manager/thresholds",
                    "Ngưỡng sức khỏe", "Cấu hình ngưỡng nhịp tim & SpO2 cho Smartwatch (UC-13)", 8),
            new PagePermissionItemResponse("MANAGER_PROFILES", UserRole.MANAGER, "/manager/profiles",
                    "Hồ sơ chung", "Xem tổng hợp hồ sơ Người cao tuổi, Staff và Người chăm sóc", 9),
            new PagePermissionItemResponse("MANAGER_FEEDBACK", UserRole.MANAGER, "/manager/feedback",
                    "Feedback Caregiver", "Tiếp nhận & xử lý phản hồi về chất lượng Người chăm sóc", 10),
            new PagePermissionItemResponse("MANAGER_IMPORT", UserRole.MANAGER, "/manager/import",
                    "Nhập Excel", "Nhập dữ liệu danh sách từ tệp Excel", 11)
    );

    private static final List<PagePermissionItemResponse> DEFAULT_STAFF_PAGES = List.of(
            new PagePermissionItemResponse("STAFF_ALERTS", UserRole.STAFF, "/staff",
                    "Cảnh báo AI & SOS",
                    "Giám sát luồng Camera, cảnh báo SOS từ Đồng hồ AI và xử lý sự cố (UC-16, UC-17, UC-18)", 1),
            new PagePermissionItemResponse("STAFF_BRIEFING", UserRole.STAFF, "/staff/briefing",
                    "Họp ca & Bàn giao", "Lập, xem và xác nhận biên bản họp ca & bàn giao ca trực", 2),
            new PagePermissionItemResponse("STAFF_FAMILIES", UserRole.STAFF, "/staff/families",
                    "Hộ được phân công", "Xem danh sách hộ Người cao tuổi & SĐT khẩn cấp được phân công", 3)
    );

    private final AdminRepository repository;
    private final ManagerRepository managers;
    private final StaffRepository staffs;
    private final FamilyMemberRepository familyMembers;
    private final ElderRepository elders;
    private final CaregiverRepository caregivers;
    private final PermissionRepository permissions;
    private final RolePermissionRepository rolePermissions;
    private final MonitoringShiftRepository monitoringShifts;
    private final EmergencyAlertRepository emergencyAlerts;
    private final ServiceRequestRepository serviceRequests;
    private final ProblemSolvingRepository problemSolvings;
    private final ShiftHandoverRepository shiftHandovers;
    private final EmergencyDispatchLogRepository dispatchLogs;
    private final ApiKeyRepository apiKeys;
    private final SystemAuditLogRepository auditLogs;
    private final WebsiteSettingRepository websiteSettings;
    private final SystemUpdateRepository systemUpdates;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;
    private final org.springframework.beans.factory.ObjectProvider<ManagedApiKeyResolver> apiKeyResolverProvider;
    private final org.springframework.beans.factory.ObjectProvider<GeminiClient> geminiClientProvider;
    private final org.springframework.beans.factory.ObjectProvider<GoogleCloudSpeechClient> speechClientProvider;

    @Override
    public AdminResponse get(CustomUserDetails actor, String id) {
        if (actor.role() != UserRole.ADMIN || !actor.id().equals(id)) {
            throw new ForbiddenException();
        }
        return repository.findById(id).map(this::toResponse).orElseThrow(ResourceNotFoundException::new);
    }

    @Override
    public PageResponse<AdminAccountResponse> listAccounts(
            CustomUserDetails actor, UserRole role, String search, int page, int size) {
        requireAdmin(actor);
        ApiPage.of(page, size);

        List<Manager> managerRows = (role == null || role == UserRole.MANAGER || role == UserRole.STAFF)
                ? safeList(managers.findAll())
                : List.of();
        Set<String> managerPhones = managerRows.stream()
                .map(Manager::getPhone)
                .filter(p -> p != null && !p.isBlank())
                .collect(Collectors.toSet());

        List<AdminAccountResponse> all = new ArrayList<>();
        if (role == null || role == UserRole.ADMIN) {
            safeList(repository.findAll()).forEach(a -> all.add(mapAdmin(a)));
        }
        if (role == null || role == UserRole.MANAGER) {
            managerRows.forEach(m -> all.add(mapManager(m)));
        }
        if (role == null || role == UserRole.STAFF) {
            safeList(staffs.findAll()).stream()
                    .filter(s -> !(s.getAccountStatus() == AccountStatus.LOCKED
                            && ARCHIVED_PROMOTED_NOTE.equals(s.getDispatchNotes())
                            && managerPhones.contains(s.getPhone())))
                    .forEach(s -> all.add(mapStaff(s)));
        }
        if (role == null || role == UserRole.FAMILY_MEMBER) {
            safeList(familyMembers.findAll()).forEach(f -> all.add(mapFamily(f)));
        }
        if (role == null || role == UserRole.CAREGIVER) {
            safeList(caregivers.findAll()).forEach(c -> all.add(mapCaregiver(c)));
        }

        String q = search != null ? search.trim().toLowerCase(Locale.ROOT) : "";
        List<AdminAccountResponse> filtered = q.isEmpty()
                ? all
                : all.stream().filter(item -> matchesSearch(item, q)).toList();

        List<AdminAccountResponse> sorted = new ArrayList<>(filtered);
        sorted.sort(Comparator.comparing(
                        AdminAccountResponse::createdAt,
                        Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(AdminAccountResponse::id, Comparator.nullsLast(Comparator.reverseOrder())));

        int total = sorted.size();
        int from = Math.min(page * size, total);
        int to = Math.min(from + size, total);
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / size);
        return new PageResponse<>(sorted.subList(from, to), page, size, total, totalPages);
    }

    @Override
    @Transactional
    public AdminAccountResponse createAccount(CustomUserDetails actor, AdminCreateAccountRequest request) {
        requireAdmin(actor);
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BadRequestException();
        }
        Admin actingAdmin = repository.findById(actor.id()).orElse(null);
        String fullName = VietnameseNameValidator.normalizeAndValidate(request.fullName(), "Họ và tên");
        String phone = normalizeAndValidatePhone(request.phone());
        String passwordHash = passwordEncoder.encode(request.password());

        return switch (request.role()) {
            case ADMIN -> {
                if (repository.existsByPhone(phone)) {
                    throw new ConflictException("Số điện thoại này đã tồn tại trong nhóm Admin.");
                }
                Admin admin = new Admin();
                admin.setFullName(fullName);
                admin.setPhone(phone);
                admin.setPasswordHash(passwordHash);
                admin.setStatus(AdminStatus.ACTIVE);
                yield mapAdmin(repository.save(admin));
            }
            case MANAGER -> {
                if (managers.existsByPhone(phone)) {
                    throw new ConflictException("Số điện thoại này đã được cấp cho một Manager khác.");
                }
                Manager manager = new Manager();
                manager.setCreatedByAdmin(actingAdmin);
                manager.setPhone(phone);
                manager.setFullName(fullName);
                manager.setPasswordHash(passwordHash);
                manager.setAccountStatus(AccountStatus.ACTIVE);
                yield mapManager(managers.save(manager));
            }
            case STAFF -> {
                if (staffs.existsByPhone(phone)) {
                    throw new ConflictException("Số điện thoại này đã được cấp cho một Staff khác.");
                }
                String backupPhone = normalizeOptionalPhone(request.backupPhone(), phone);
                String staffCode = resolveStaffCodeForCreate(request.staffCode());
                Staff staff = new Staff();
                staff.setStaffCode(staffCode);
                staff.setCreatedByAdmin(actingAdmin);
                staff.setPhone(phone);
                staff.setBackupPhone(backupPhone);
                staff.setFullName(fullName);
                staff.setPasswordHash(passwordHash);
                staff.setWorkShift(request.workShift() != null ? request.workShift() : WorkShift.MORNING);
                staff.setMonitoringZone(normalizeOrDefault(request.monitoringZone(), "Cụm Camera AI Trung tâm"));
                staff.setEmergencySkills(normalizeOrDefault(
                        request.emergencySkills(), "Giám sát Camera AI, Xử lý SOS, Điều phối 115"));
                staff.setMaxConcurrentElders(request.maxConcurrentElders() != null ? request.maxConcurrentElders() : 10);
                staff.setIsOnlineOnDuty(false);
                staff.setAccountStatus(AccountStatus.ACTIVE);
                yield mapStaff(staffs.save(staff));
            }
            case FAMILY_MEMBER -> {
                if (familyMembers.existsByPhone(phone)) {
                    throw new ConflictException();
                }
                FamilyMember family = new FamilyMember();
                family.setManagedByAdmin(actingAdmin);
                family.setPhone(phone);
                family.setFullName(fullName);
                family.setPasswordHash(passwordHash);
                family.setAccountStatus(AccountStatus.ACTIVE);
                yield mapFamily(familyMembers.save(family));
            }
            case CAREGIVER -> {
                if (caregivers.existsByPhone(phone)) {
                    throw new ConflictException();
                }
                Caregiver caregiver = new Caregiver();
                caregiver.setPhone(phone);
                caregiver.setFullName(fullName);
                caregiver.setPasswordHash(passwordHash);
                caregiver.setRecruitmentStatus(RecruitmentStatus.PENDING);
                caregiver.setAccountStatus(AccountStatus.ACTIVE);
                yield mapCaregiver(caregivers.save(caregiver));
            }
            case ELDER -> throw new BadRequestException("Tài khoản Người cao tuổi được quản lý qua màn hình Quản lý Người cao tuổi.");
        };
    }

    @Override
    @Transactional
    public AdminAccountResponse updateAccount(
            CustomUserDetails actor, UserRole targetRole, String id, AdminUpdateAccountRequest request) {
        requireAdmin(actor);
        String fullName = VietnameseNameValidator.normalizeAndValidate(request.fullName(), "Họ và tên");
        String phone = normalizeAndValidatePhone(request.phone());
        String newPasswordHash = encodeOptionalPassword(request.password());

        if (request.newRole() != null && request.newRole() != targetRole) {
            return switchStaffManagerRole(actor, targetRole, request.newRole(), id, fullName, phone, newPasswordHash,
                    request);
        }

        return switch (targetRole) {
            case ADMIN -> {
                Admin admin = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
                if (repository.existsByPhoneAndIdNot(phone, id)) {
                    throw new ConflictException("Số điện thoại đã tồn tại.");
                }
                admin.setFullName(fullName);
                admin.setPhone(phone);
                if (newPasswordHash != null) {
                    admin.setPasswordHash(newPasswordHash);
                }
                yield mapAdmin(repository.save(admin));
            }
            case MANAGER -> {
                Manager manager = managers.findById(id).orElseThrow(ResourceNotFoundException::new);
                if (managers.existsByPhoneAndIdNot(phone, id)) {
                    throw new ConflictException("Số điện thoại này đã được dùng bởi Manager khác.");
                }
                manager.setFullName(fullName);
                manager.setPhone(phone);
                if (newPasswordHash != null) {
                    manager.setPasswordHash(newPasswordHash);
                }
                if (request.status() != null) {
                    manager.setAccountStatus(request.status());
                }
                yield mapManager(managers.save(manager));
            }
            case STAFF -> {
                Staff staff = staffs.findById(id).orElseThrow(ResourceNotFoundException::new);
                if (staffs.existsByPhoneAndIdNot(phone, id)) {
                    throw new ConflictException("Số điện thoại này đã được dùng bởi Staff khác.");
                }
                if (request.staffCode() != null && !request.staffCode().isBlank()) {
                    String code = request.staffCode().trim().toUpperCase(Locale.ROOT);
                    if (staffs.existsByStaffCodeAndIdNot(code, id)) {
                        throw new ConflictException("Mã nhân viên " + code + " đã tồn tại.");
                    }
                    staff.setStaffCode(code);
                }
                if (request.backupPhone() != null) {
                    staff.setBackupPhone(normalizeOptionalPhone(request.backupPhone(), phone));
                }
                staff.setFullName(fullName);
                staff.setPhone(phone);
                if (newPasswordHash != null) {
                    staff.setPasswordHash(newPasswordHash);
                }
                if (request.workShift() != null) {
                    staff.setWorkShift(request.workShift());
                }
                if (request.monitoringZone() != null) {
                    staff.setMonitoringZone(normalizeOrDefault(request.monitoringZone(), "Cụm Camera AI Trung tâm"));
                }
                if (request.emergencySkills() != null) {
                    staff.setEmergencySkills(normalizeOrDefault(
                            request.emergencySkills(), "Giám sát Camera AI, Xử lý SOS, Điều phối 115"));
                }
                if (request.maxConcurrentElders() != null) {
                    staff.setMaxConcurrentElders(request.maxConcurrentElders());
                }
                if (request.status() != null) {
                    staff.setAccountStatus(request.status());
                    if (request.status() == AccountStatus.LOCKED) {
                        staff.setIsOnlineOnDuty(false);
                    }
                }
                yield mapStaff(staffs.save(staff));
            }
            case FAMILY_MEMBER -> {
                FamilyMember family = familyMembers.findById(id).orElseThrow(ResourceNotFoundException::new);
                if (familyMembers.existsByPhoneAndIdNot(phone, id)) {
                    throw new ConflictException();
                }
                family.setFullName(fullName);
                family.setPhone(phone);
                if (newPasswordHash != null) {
                    family.setPasswordHash(newPasswordHash);
                }
                if (request.status() != null) {
                    family.setAccountStatus(request.status());
                }
                yield mapFamily(familyMembers.save(family));
            }
            case CAREGIVER -> {
                Caregiver caregiver = caregivers.findById(id).orElseThrow(ResourceNotFoundException::new);
                if (caregivers.existsByPhoneAndIdNot(phone, id)) {
                    throw new ConflictException();
                }
                caregiver.setFullName(fullName);
                caregiver.setPhone(phone);
                if (newPasswordHash != null) {
                    caregiver.setPasswordHash(newPasswordHash);
                }
                if (request.status() != null) {
                    caregiver.setAccountStatus(request.status());
                }
                yield mapCaregiver(caregivers.save(caregiver));
            }
            case ELDER -> throw new BadRequestException("Tài khoản Người cao tuổi được quản lý qua màn hình Quản lý Người cao tuổi.");
        };
    }

    private AdminAccountResponse switchStaffManagerRole(
            CustomUserDetails actor,
            UserRole currentRole,
            UserRole nextRole,
            String id,
            String fullName,
            String phone,
            String newPasswordHash,
            AdminUpdateAccountRequest request) {
        Admin actingAdmin = repository.findById(actor.id()).orElse(null);

        if (currentRole == UserRole.STAFF && nextRole == UserRole.MANAGER) {
            Staff staff = staffs.findById(id).orElseThrow(ResourceNotFoundException::new);
            if (managers.existsByPhone(phone)) {
                throw new ConflictException("Số điện thoại " + phone + " đã tồn tại ở vai trò Manager.");
            }
            String passwordHash = newPasswordHash != null ? newPasswordHash : staff.getPasswordHash();
            AccountStatus status = request.status() != null ? request.status() : staff.getAccountStatus();

            safeList(elders.findByAssignedStaff_Id(id)).forEach(e -> {
                e.setAssignedStaff(null);
                elders.save(e);
            });
            safeList(emergencyAlerts.findByAssignedStaff_Id(id)).forEach(a -> {
                a.setAssignedStaff(null);
                emergencyAlerts.save(a);
            });
            safeList(shiftHandovers.findByReceivedByStaff_Id(id)).forEach(h -> {
                h.setReceivedByStaff(null);
                shiftHandovers.save(h);
            });

            boolean hasAuditLogs = problemSolvings.existsByStaff_Id(id)
                    || shiftHandovers.existsByHandedOverByStaff_Id(id)
                    || dispatchLogs.existsByStaff_Id(id);
            if (hasAuditLogs) {
                staff.setAccountStatus(AccountStatus.LOCKED);
                staff.setIsOnlineOnDuty(false);
                staff.setDispatchNotes(ARCHIVED_PROMOTED_NOTE);
                staffs.save(staff);
            } else {
                List<com.carenest.backend.entity.MonitoringShift> shifts = safeList(monitoringShifts.findByStaff_Id(id));
                if (!shifts.isEmpty()) {
                    monitoringShifts.deleteAll(shifts);
                }
                staffs.delete(staff);
            }

            Manager manager = new Manager();
            manager.setCreatedByAdmin(actingAdmin != null ? actingAdmin : staff.getCreatedByAdmin());
            manager.setFullName(fullName);
            manager.setPhone(phone);
            manager.setPasswordHash(passwordHash);
            manager.setAccountStatus(status);
            return mapManager(managers.save(manager));
        }

        if (currentRole == UserRole.MANAGER && nextRole == UserRole.STAFF) {
            Manager manager = managers.findById(id).orElseThrow(ResourceNotFoundException::new);
            cleanupArchivedStaffStub(phone);
            if (staffs.existsByPhone(phone)) {
                throw new ConflictException("Số điện thoại " + phone + " đã tồn tại ở vai trò Staff.");
            }
            String passwordHash = newPasswordHash != null ? newPasswordHash : manager.getPasswordHash();
            AccountStatus status = request.status() != null ? request.status() : manager.getAccountStatus();
            String staffCode = resolveStaffCodeForCreate(request.staffCode());
            String backupPhone = normalizeOptionalPhone(request.backupPhone(), phone);

            safeList(elders.findByManagedByManager_Id(id)).forEach(e -> {
                e.setManagedByManager(null);
                elders.save(e);
            });
            safeList(caregivers.findByApprovedByManager_Id(id)).forEach(c -> {
                c.setApprovedByManager(null);
                caregivers.save(c);
            });
            safeList(serviceRequests.findByManager_Id(id)).forEach(sr -> {
                sr.setManager(null);
                serviceRequests.save(sr);
            });
            managers.delete(manager);

            Staff staff = new Staff();
            staff.setStaffCode(staffCode);
            staff.setCreatedByAdmin(actingAdmin != null ? actingAdmin : manager.getCreatedByAdmin());
            staff.setFullName(fullName);
            staff.setPhone(phone);
            staff.setBackupPhone(backupPhone);
            staff.setPasswordHash(passwordHash);
            staff.setWorkShift(request.workShift() != null ? request.workShift() : WorkShift.MORNING);
            staff.setMonitoringZone(normalizeOrDefault(request.monitoringZone(), "Cụm Camera AI Trung tâm"));
            staff.setEmergencySkills(normalizeOrDefault(
                    request.emergencySkills(), "Giám sát Camera AI, Xử lý SOS, Điều phối 115"));
            staff.setMaxConcurrentElders(request.maxConcurrentElders() != null ? request.maxConcurrentElders() : 10);
            staff.setIsOnlineOnDuty(false);
            staff.setAccountStatus(status);
            return mapStaff(staffs.save(staff));
        }

        throw new BadRequestException("Chỉ hỗ trợ chuyển đổi vai trò giữa Staff trực camera và Manager.");
    }

    private void cleanupArchivedStaffStub(String phone) {
        staffs.findByPhone(phone)
                .filter(s -> s.getAccountStatus() == AccountStatus.LOCKED
                        && ARCHIVED_PROMOTED_NOTE.equals(s.getDispatchNotes())
                        && !problemSolvings.existsByStaff_Id(s.getId())
                        && !shiftHandovers.existsByHandedOverByStaff_Id(s.getId())
                        && !dispatchLogs.existsByStaff_Id(s.getId()))
                .ifPresent(staffs::delete);
    }

    @Override
    @Transactional
    public AdminAccountResponse updateAccountStatus(
            CustomUserDetails actor, UserRole targetRole, String id, AdminAccountStatusRequest request) {
        requireAdmin(actor);
        Boolean resolved = request.resolvedLocked();
        if (resolved == null) {
            throw new BadRequestException();
        }
        boolean lock = resolved;
        if (targetRole == UserRole.ADMIN && actor.id().equals(id) && lock) {
            throw new BadRequestException();
        }
        return switch (targetRole) {
            case ADMIN -> {
                Admin admin = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
                admin.setStatus(lock ? AdminStatus.INACTIVE : AdminStatus.ACTIVE);
                yield mapAdmin(repository.save(admin));
            }
            case MANAGER -> {
                Manager manager = managers.findById(id).orElseThrow(ResourceNotFoundException::new);
                manager.setAccountStatus(lock ? AccountStatus.LOCKED : AccountStatus.ACTIVE);
                yield mapManager(managers.save(manager));
            }
            case STAFF -> {
                Staff staff = staffs.findById(id).orElseThrow(ResourceNotFoundException::new);
                staff.setAccountStatus(lock ? AccountStatus.LOCKED : AccountStatus.ACTIVE);
                if (lock) {
                    staff.setIsOnlineOnDuty(false);
                }
                yield mapStaff(staffs.save(staff));
            }
            case FAMILY_MEMBER -> {
                FamilyMember family = familyMembers.findById(id).orElseThrow(ResourceNotFoundException::new);
                family.setAccountStatus(lock ? AccountStatus.LOCKED : AccountStatus.ACTIVE);
                yield mapFamily(familyMembers.save(family));
            }
            case CAREGIVER -> {
                Caregiver caregiver = caregivers.findById(id).orElseThrow(ResourceNotFoundException::new);
                caregiver.setAccountStatus(lock ? AccountStatus.LOCKED : AccountStatus.ACTIVE);
                yield mapCaregiver(caregivers.save(caregiver));
            }
            case ELDER -> throw new BadRequestException("Tài khoản Người cao tuổi được quản lý qua màn hình Quản lý Người cao tuổi.");
        };
    }

    @Override
    public List<RolePermissionMatrixResponse> getRolesPermissions(CustomUserDetails actor) {
        requireAdmin(actor);
        Map<UserRole, List<PagePermissionItemResponse>> catalogByRole = loadPageCatalogByRole();
        Map<UserRole, RolePermissionMatrixResponse> defaults = defaultRoleMatrixMap(catalogByRole);
        Map<UserRole, RolePermission> persisted = new EnumMap<>(UserRole.class);
        for (RolePermission row : safeList(rolePermissions.findAll())) {
            if (row != null && row.getRoleCode() != null) {
                persisted.put(row.getRoleCode(), row);
            }
        }
        List<RolePermissionMatrixResponse> result = new ArrayList<>();
        for (UserRole roleCode : MATRIX_ROLES) {
            List<PagePermissionItemResponse> pageCatalog = catalogByRole.getOrDefault(roleCode, List.of());
            RolePermission saved = persisted.get(roleCode);
            if (saved != null) {
                result.add(toRolePermissionResponse(saved, pageCatalog));
            } else {
                result.add(defaults.get(roleCode));
            }
        }
        return result;
    }

    @Override
    @Transactional
    public RolePermissionMatrixResponse updateRolePermissions(
            CustomUserDetails actor, UserRole role, UpdateRolePermissionRequest request) {
        requireAdmin(actor);
        if (role != UserRole.MANAGER && role != UserRole.STAFF) {
            throw new BadRequestException("Chỉ được phép chỉnh sửa quyền của vai trò Staff hoặc Manager.");
        }
        Map<UserRole, List<PagePermissionItemResponse>> catalogByRole = loadPageCatalogByRole();
        List<PagePermissionItemResponse> pageCatalog = catalogByRole.getOrDefault(role, List.of());
        Set<String> validCodes = pageCatalog.stream()
                .map(PagePermissionItemResponse::code)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        List<String> requestedCodes = cleanStringList(request.allowedPermissions());
        for (String code : requestedCodes) {
            if (!validCodes.contains(code)) {
                throw new BadRequestException("Không thể thêm quyền ngoài danh sách quyền trang cố định: " + code);
            }
        }
        // Giữ nguyên thứ tự sortOrder của bảng permissions
        List<String> orderedAllowed = pageCatalog.stream()
                .map(PagePermissionItemResponse::code)
                .filter(requestedCodes::contains)
                .toList();

        RolePermissionMatrixResponse fallback = defaultRoleMatrixMap(catalogByRole).get(role);
        Admin actingAdmin = repository.findById(actor.id()).orElse(null);

        List<String> cleanRestricted = request.restrictedPermissions() != null
                ? cleanStringList(request.restrictedPermissions())
                : (fallback != null ? fallback.restrictedPermissions() : List.of());

        RolePermission entity = rolePermissions.findByRoleCode(role).orElseGet(RolePermission::new);
        entity.setRoleCode(role);
        entity.setDisplayName(request.displayName().trim());
        entity.setPortal(request.portal() != null && !request.portal().isBlank()
                ? request.portal().trim()
                : (fallback != null ? fallback.portal() : "Web Portal"));
        entity.setSummary(request.summary().trim());
        entity.setAllowedPermissions(objectMapper.valueToTree(orderedAllowed));
        entity.setRestrictedPermissions(objectMapper.valueToTree(cleanRestricted));
        entity.setUpdatedByAdmin(actingAdmin);
        entity.setUpdatedAt(LocalDateTime.now());
        return toRolePermissionResponse(rolePermissions.save(entity), pageCatalog);
    }

    public List<PagePermissionItemResponse> getCatalogForRole(UserRole role) {
        return loadPageCatalogByRole().getOrDefault(role, List.of());
    }

    public List<String> getEffectiveAllowedCodesForRole(UserRole role) {
        if (role != UserRole.MANAGER && role != UserRole.STAFF) {
            return List.of();
        }
        List<PagePermissionItemResponse> catalog = getCatalogForRole(role);
        Set<String> validCodes = catalog.stream()
                .map(PagePermissionItemResponse::code)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        return rolePermissions.findByRoleCode(role)
                .map(saved -> {
                    List<String> fromDb = fromJsonStringList(saved.getAllowedPermissions());
                    return fromDb.stream().filter(validCodes::contains).toList();
                })
                .orElseGet(() -> new ArrayList<>(validCodes));
    }

    private RolePermissionMatrixResponse toRolePermissionResponse(
            RolePermission entity, List<PagePermissionItemResponse> pageCatalog) {
        boolean editable = entity.getRoleCode() == UserRole.MANAGER || entity.getRoleCode() == UserRole.STAFF;
        List<String> allowed = fromJsonStringList(entity.getAllowedPermissions());
        if (editable && !pageCatalog.isEmpty()) {
            Set<String> validCodes = pageCatalog.stream()
                    .map(PagePermissionItemResponse::code)
                    .collect(Collectors.toSet());
            allowed = allowed.stream().filter(validCodes::contains).toList();
        }
        return new RolePermissionMatrixResponse(
                entity.getRoleCode(),
                entity.getDisplayName(),
                entity.getPortal(),
                entity.getSummary(),
                allowed,
                fromJsonStringList(entity.getRestrictedPermissions()),
                editable,
                entity.getUpdatedAt(),
                pageCatalog);
    }

    private Map<UserRole, List<PagePermissionItemResponse>> loadPageCatalogByRole() {
        Map<UserRole, List<PagePermissionItemResponse>> map = new EnumMap<>(UserRole.class);
        List<Permission> dbRows = safeList(permissions.findAllByOrderByRoleCodeAscSortOrderAsc());
        if (!dbRows.isEmpty()) {
            for (Permission p : dbRows) {
                if (p.getRoleCode() == UserRole.MANAGER || p.getRoleCode() == UserRole.STAFF) {
                    map.computeIfAbsent(p.getRoleCode(), k -> new ArrayList<>())
                            .add(new PagePermissionItemResponse(
                                    p.getCode(),
                                    p.getRoleCode(),
                                    p.getPagePath(),
                                    p.getPageTitle(),
                                    p.getDescription(),
                                    p.getSortOrder() != null ? p.getSortOrder() : 0));
                }
            }
        }
        map.putIfAbsent(UserRole.MANAGER, DEFAULT_MANAGER_PAGES);
        map.putIfAbsent(UserRole.STAFF, DEFAULT_STAFF_PAGES);
        return map;
    }

    private Map<UserRole, RolePermissionMatrixResponse> defaultRoleMatrixMap(
            Map<UserRole, List<PagePermissionItemResponse>> catalogByRole) {
        Map<UserRole, RolePermissionMatrixResponse> map = new EnumMap<>(UserRole.class);
        List<PagePermissionItemResponse> mgrPages = catalogByRole.getOrDefault(UserRole.MANAGER, DEFAULT_MANAGER_PAGES);
        List<PagePermissionItemResponse> stfPages = catalogByRole.getOrDefault(UserRole.STAFF, DEFAULT_STAFF_PAGES);

        map.put(UserRole.MANAGER, new RolePermissionMatrixResponse(
                UserRole.MANAGER,
                "Manager · Quản lý hồ sơ & Điều phối",
                "Web Portal",
                "Quản lý & chỉnh sửa hồ sơ/tài khoản Người cao tuổi và liên hệ khẩn cấp (UC-05), điều phối Staff & ca trực, quản lý thiết bị & ngưỡng sinh hiệu, xét duyệt Người chăm sóc.",
                mgrPages.stream().map(PagePermissionItemResponse::code).toList(),
                List.of(
                        "Không thay đổi cấu hình bảo trì Server & khóa tài khoản Admin",
                        "Không xem/quản lý biên bản họp ca nội bộ của Staff"
                ),
                true,
                null,
                mgrPages
        ));
        map.put(UserRole.STAFF, new RolePermissionMatrixResponse(
                UserRole.STAFF,
                "Monitoring Staff · Nhân viên trực Camera",
                "Web Portal",
                "Chuyên trách giám sát Camera & Đồng hồ AI, xử lý sự cố SOS/xác minh giọng nói/gọi 115 và bàn giao biên bản họp ca.",
                stfPages.stream().map(PagePermissionItemResponse::code).toList(),
                List.of(
                        "Không tạo, chỉnh sửa hay xóa hồ sơ Người cao tuổi hoặc Người chăm sóc",
                        "Không truy cập hồ sơ ngoài danh sách hộ gia đình được phân công"
                ),
                true,
                null,
                stfPages
        ));
        map.put(UserRole.ADMIN, new RolePermissionMatrixResponse(
                UserRole.ADMIN,
                "Admin · Quản trị hệ thống",
                "Web Portal",
                "Quản lý tài khoản Staff & Manager cùng toàn hệ thống, cấu hình phân quyền vai trò, bảo trì Server & API AI, tiếp nhận Feedback hệ thống/AI.",
                List.of(
                        "Tạo, chỉnh sửa, đổi vai trò và khóa/mở khóa tài khoản Staff & Manager",
                        "Chỉnh sửa phân quyền trang của Staff & Manager",
                        "Bảo trì Server & Cụm API AI",
                        "Tiếp nhận Feedback về AI & Hệ thống"
                ),
                List.of(
                        "Không tự ý truy cập luồng Camera riêng tư của hộ gia đình",
                        "Không trực tiếp xử lý ca trực SOS thay Staff"
                ),
                false,
                null,
                List.of()
        ));
        map.put(UserRole.FAMILY_MEMBER, new RolePermissionMatrixResponse(
                UserRole.FAMILY_MEMBER,
                "User · Người giám hộ",
                "Mobile App",
                "Tài khoản Người giám hộ đăng ký theo dõi cùng Người cao tuổi (quan hệ nhiều-nhiều, không chỉnh sửa quyền).",
                List.of(
                        "Đăng ký tài khoản qua SĐT 10 số & xác thực OTP ngẫu nhiên",
                        "Tạo mới & chỉnh sửa hồ sơ Người cao tuổi và SĐT khẩn cấp",
                        "Theo dõi chỉ số sinh tồn, cài đặt AI Companion và đặt lịch Người chăm sóc"
                ),
                List.of(
                        "Không truy cập cổng quản trị Web",
                        "Không xem hồ sơ của người dùng khác"
                ),
                false,
                null,
                List.of()
        ));
        map.put(UserRole.CAREGIVER, new RolePermissionMatrixResponse(
                UserRole.CAREGIVER,
                "Caregiver · Đối tác Người chăm sóc",
                "Mobile App",
                "Đăng ký đối tác Người chăm sóc tại nhà qua Mobile, nộp hồ sơ xác minh và nhận ca dịch vụ (không chỉnh sửa quyền).",
                List.of(
                        "Đăng ký tài khoản Người chăm sóc qua SĐT 10 số & OTP ngẫu nhiên",
                        "Nộp hồ sơ chuyên môn và giấy tờ xác minh để Manager xét duyệt",
                        "Nhận và thực hiện yêu cầu dịch vụ chăm sóc tại nhà"
                ),
                List.of(
                        "Không truy cập cổng quản trị Web hoặc Camera giám sát gia đình",
                        "Không tạo/chỉnh sửa hồ sơ Người cao tuổi"
                ),
                false,
                null,
                List.of()
        ));
        return map;
    }

    private void requireAdmin(CustomUserDetails actor) {
        if (actor == null || actor.role() != UserRole.ADMIN) {
            throw new ForbiddenException();
        }
    }

    private <T> List<T> safeList(List<T> list) {
        return list == null ? List.of() : list;
    }

    private boolean matchesSearch(AdminAccountResponse item, String q) {
        return contains(item.fullName(), q)
                || contains(item.phone(), q)
                || contains(item.identifier(), q)
                || contains(item.staffCode(), q)
                || contains(item.monitoringZone(), q)
                || contains(item.role().name(), q);
    }

    private boolean contains(String value, String q) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(q);
    }

    private AdminAccountResponse mapAdmin(Admin e) {
        return new AdminAccountResponse(e.getId(), UserRole.ADMIN, UserRole.ADMIN, e.getPhone(),
                e.getPhone(), e.getFullName(), e.getStatus().name(), e.getStatus() == AdminStatus.INACTIVE,
                null, null, e.getCreatedAt(), null, null, null, null, null);
    }

    private AdminAccountResponse mapManager(Manager e) {
        return new AdminAccountResponse(e.getId(), UserRole.MANAGER, UserRole.MANAGER, e.getPhone(),
                e.getPhone(), e.getFullName(), e.getAccountStatus().name(),
                e.getAccountStatus() == AccountStatus.LOCKED, null, null, e.getCreatedAt(),
                null, null, null, null, null);
    }

    private AdminAccountResponse mapStaff(Staff e) {
        return new AdminAccountResponse(e.getId(), UserRole.STAFF, UserRole.STAFF, e.getPhone(),
                e.getPhone(), e.getFullName(), e.getAccountStatus().name(),
                e.getAccountStatus() == AccountStatus.LOCKED, e.getWorkShift(), null, e.getCreatedAt(),
                e.getStaffCode(), e.getBackupPhone(), e.getMonitoringZone(), e.getEmergencySkills(),
                e.getMaxConcurrentElders());
    }

    private AdminAccountResponse mapFamily(FamilyMember e) {
        return new AdminAccountResponse(e.getId(), UserRole.FAMILY_MEMBER, UserRole.FAMILY_MEMBER, e.getPhone(),
                e.getPhone(), e.getFullName(), e.getAccountStatus().name(),
                e.getAccountStatus() == AccountStatus.LOCKED, null, null, e.getCreatedAt());
    }

    private AdminAccountResponse mapCaregiver(Caregiver e) {
        return new AdminAccountResponse(e.getId(), UserRole.CAREGIVER, UserRole.CAREGIVER, e.getPhone(),
                e.getPhone(), e.getFullName(), e.getAccountStatus().name(),
                e.getAccountStatus() == AccountStatus.LOCKED, null, e.getRecruitmentStatus(), e.getCreatedAt());
    }

    private AdminResponse toResponse(Admin entity) {
        return new AdminResponse(
                entity.getId(),
                entity.getFullName(),
                entity.getPhone(),
                entity.getStatus(),
                entity.getCreatedAt());
    }

    private String normalizeAndValidatePhone(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException();
        }
        String trimmed = raw.trim();
        if (!PHONE_PATTERN.matcher(trimmed).matches()) {
            throw new BadRequestException();
        }
        return trimmed;
    }

    private String normalizeOptionalPhone(String raw, String primaryPhone) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = normalizeAndValidatePhone(raw);
        if (trimmed.equals(primaryPhone)) {
            throw new BadRequestException("Số điện thoại dự phòng phải khác số điện thoại đăng nhập chính.");
        }
        return trimmed;
    }

    private String encodeOptionalPassword(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() < 8 || trimmed.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BadRequestException("Mật khẩu phải từ 8 đến 72 ký tự.");
        }
        return passwordEncoder.encode(trimmed);
    }

    private String resolveStaffCodeForCreate(String rawCode) {
        if (rawCode == null || rawCode.isBlank()) {
            return "STF-" + UUID.randomUUID().toString().replace("-", "").substring(0, 4).toUpperCase(Locale.ROOT);
        }
        String normalized = rawCode.trim().toUpperCase(Locale.ROOT);
        if (staffs.existsByStaffCode(normalized)) {
            throw new ConflictException("Mã nhân viên " + normalized + " đã tồn tại.");
        }
        return normalized;
    }

    private String normalizeOrDefault(String raw, String fallback) {
        return (raw == null || raw.isBlank()) ? fallback : raw.trim();
    }

    private List<String> cleanStringList(List<String> items) {
        if (items == null) {
            return List.of();
        }
        return items.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
    }

    private List<String> fromJsonStringList(JsonNode node) {
        if (node == null || !node.isArray()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (JsonNode child : node) {
            if (child != null && child.isTextual() && !child.asText().isBlank()) {
                result.add(child.asText().trim());
            }
        }
        return result;
    }

    private ManagedApiKeyResolver resolver() {
        ManagedApiKeyResolver bean = apiKeyResolverProvider.getIfAvailable();
        return bean != null ? bean : new ManagedApiKeyResolver(apiKeys, "", "", "");
    }

    @Override
    public List<ApiKeyResponse> listApiKeys(CustomUserDetails actor) {
        requireAdmin(actor);
        List<ApiKey> all = safeList(apiKeys.findAllByOrderByCreatedAtDesc());
        Map<String, String> activeIdByProvider = new HashMap<>();
        for (ApiKey k : all) {
            if ("ACTIVE".equalsIgnoreCase(k.getStatus())
                    && !ManagedApiKeyResolver.PROVIDER_CUSTOM.equalsIgnoreCase(k.getProvider())) {
                activeIdByProvider.putIfAbsent(k.getProvider(), k.getId());
            }
        }
        return all.stream()
                .map(k -> toApiKeyResponse(k, null, k.getId().equals(activeIdByProvider.get(k.getProvider()))))
                .toList();
    }

    @Override
    public List<ApiKeyRuntimeStatusResponse> getApiKeyRuntimeStatuses(CustomUserDetails actor) {
        requireAdmin(actor);
        return resolver().getRuntimeStatuses();
    }

    @Override
    @Transactional
    public ApiKeyResponse createApiKey(CustomUserDetails actor, ApiKeyCreateRequest request) {
        requireAdmin(actor);
        ManagedApiKeyResolver keyResolver = resolver();
        Admin actingAdmin = repository.findById(actor.id()).orElse(null);

        String provider = keyResolver.normalizeProvider(request.provider(), request.scope());
        String scope = keyResolver.defaultScopeForProvider(provider, request.scope());
        String suppliedSecret = request.apiKeyValue() != null ? request.apiKeyValue().trim() : "";

        String rawSecret;
        if (!suppliedSecret.isBlank()) {
            rawSecret = suppliedSecret;
        } else if (ManagedApiKeyResolver.PROVIDER_CUSTOM.equals(provider)) {
            rawSecret = generateApiKeySecret();
        } else {
            throw new BadRequestException(
                    "Vui lòng nhập giá trị " + keyResolver.envVarName(provider) + " lấy từ Google Console.");
        }

        if (Boolean.TRUE.equals(request.revokeExistingForProvider())
                && !ManagedApiKeyResolver.PROVIDER_CUSTOM.equals(provider)) {
            LocalDateTime now = LocalDateTime.now();
            for (ApiKey existing : safeList(apiKeys.findByProviderAndStatusOrderByCreatedAtDesc(provider, "ACTIVE"))) {
                existing.setStatus("REVOKED");
                existing.setRevokedAt(now);
                apiKeys.save(existing);
            }
        }

        ApiKey entity = new ApiKey();
        entity.setName(request.name().trim());
        entity.setProvider(provider);
        entity.setKeyPrefix(keyResolver.prefixOf(rawSecret));
        entity.setKeyMask(keyResolver.maskSecret(rawSecret));
        entity.setKeyHash(keyResolver.sha256Hex(rawSecret));
        entity.setSecretCiphertext(keyResolver.encrypt(rawSecret));
        entity.setScope(scope);
        entity.setStatus("ACTIVE");
        entity.setLastTestStatus("UNTESTED");
        entity.setLastTestMessage("Chưa kiểm tra kết nối");
        entity.setCreatedByAdmin(actingAdmin);

        ApiKey saved = apiKeys.save(entity);
        boolean inUse = !ManagedApiKeyResolver.PROVIDER_CUSTOM.equals(provider);
        return toApiKeyResponse(saved, suppliedSecret.isBlank() ? rawSecret : null, inUse);
    }

    @Override
    @Transactional
    public ApiKeyResponse rotateApiKey(CustomUserDetails actor, String id, ApiKeyRotateRequest request) {
        requireAdmin(actor);
        ManagedApiKeyResolver keyResolver = resolver();
        Admin actingAdmin = repository.findById(actor.id()).orElse(null);
        ApiKey oldKey = apiKeys.findById(id).orElseThrow(ResourceNotFoundException::new);

        String rawSecret = request.newApiKeyValue().trim();
        if (rawSecret.isBlank()) {
            throw new BadRequestException("Giá trị API Key mới không được để trống.");
        }

        if (Boolean.TRUE.equals(request.revokeOldKey())) {
            oldKey.setStatus("REVOKED");
            oldKey.setRevokedAt(LocalDateTime.now());
            apiKeys.save(oldKey);
        }

        String nextName = (request.name() != null && !request.name().isBlank())
                ? request.name().trim()
                : (oldKey.getName() + " (Thay khóa)");
        if (nextName.length() > 120) {
            nextName = nextName.substring(0, 120);
        }

        ApiKey rotated = new ApiKey();
        rotated.setName(nextName);
        rotated.setProvider(oldKey.getProvider());
        rotated.setScope(oldKey.getScope());
        rotated.setKeyPrefix(keyResolver.prefixOf(rawSecret));
        rotated.setKeyMask(keyResolver.maskSecret(rawSecret));
        rotated.setKeyHash(keyResolver.sha256Hex(rawSecret));
        rotated.setSecretCiphertext(keyResolver.encrypt(rawSecret));
        rotated.setStatus("ACTIVE");
        rotated.setLastTestStatus("UNTESTED");
        rotated.setLastTestMessage("Khóa mới đã nạp — bấm Kiểm tra để xác nhận kết nối.");
        rotated.setCreatedByAdmin(actingAdmin);

        ApiKey saved = apiKeys.save(rotated);
        boolean inUse = !ManagedApiKeyResolver.PROVIDER_CUSTOM.equals(saved.getProvider());
        return toApiKeyResponse(saved, null, inUse);
    }

    @Override
    @Transactional
    public ApiKeyResponse testApiKey(CustomUserDetails actor, String id) {
        requireAdmin(actor);
        ManagedApiKeyResolver keyResolver = resolver();
        ApiKey entity = apiKeys.findById(id).orElseThrow(ResourceNotFoundException::new);
        if ("REVOKED".equalsIgnoreCase(entity.getStatus())) {
            throw new BadRequestException("API Key này đã bị thu hồi, không thể sử dụng hoặc kiểm tra.");
        }

        String rawSecret = keyResolver.decrypt(entity.getSecretCiphertext());
        LocalDateTime now = LocalDateTime.now();
        boolean ok;
        String msg;

        if (ManagedApiKeyResolver.PROVIDER_GEMINI.equalsIgnoreCase(entity.getProvider())) {
            if (rawSecret == null || rawSecret.isBlank()) {
                ok = false;
                msg = "Không có giá trị GEMINI_API_KEY để kiểm tra.";
            } else {
                GeminiClient client = geminiClientProvider.getIfAvailable();
                if (client == null) {
                    ok = false;
                    msg = "GeminiClient chưa sẵn sàng trong backend.";
                } else {
                    GeminiClient.ProbeResult probe = client.testConnection(rawSecret);
                    ok = probe.success();
                    msg = probe.message();
                }
            }
        } else if (ManagedApiKeyResolver.PROVIDER_GOOGLE_CLOUD.equalsIgnoreCase(entity.getProvider())) {
            if (rawSecret == null || rawSecret.isBlank()) {
                ok = false;
                msg = "Không có giá trị GOOGLE_CLOUD_API_KEY để kiểm tra.";
            } else {
                GoogleCloudSpeechClient client = speechClientProvider.getIfAvailable();
                if (client == null) {
                    ok = false;
                    msg = "GoogleCloudSpeechClient chưa sẵn sàng trong backend.";
                } else {
                    GoogleCloudSpeechClient.ProbeResult probe = client.testConnection(rawSecret);
                    ok = probe.success();
                    msg = probe.message();
                }
            }
        } else {
            ok = entity.getKeyHash() != null && !entity.getKeyHash().isBlank();
            msg = ok
                    ? "Khóa tích hợp nội bộ đang ACTIVE (mã hóa SHA-256 hợp lệ)."
                    : "Khóa không hợp lệ.";
        }

        entity.setLastTestedAt(now);
        entity.setLastTestStatus(ok ? "VERIFIED" : "FAILED");
        entity.setLastTestMessage(msg != null && msg.length() > 255 ? msg.substring(0, 255) : msg);
        if (ok) {
            entity.setLastUsedAt(now);
        }
        ApiKey saved = apiKeys.save(entity);
        boolean inUse = isNewestActiveForProvider(saved);
        return toApiKeyResponse(saved, null, inUse);
    }

    @Override
    @Transactional
    public ApiKeyRuntimeStatusResponse testRuntimeProviderKey(CustomUserDetails actor, String provider) {
        requireAdmin(actor);
        ManagedApiKeyResolver keyResolver = resolver();
        String normProvider = keyResolver.normalizeProvider(provider, provider);
        Optional<ApiKey> dbActive = keyResolver.findEffectiveDbKey(normProvider);
        if (dbActive.isPresent()) {
            ApiKeyResponse tested = testApiKey(actor, dbActive.get().getId());
            return new ApiKeyRuntimeStatusResponse(
                    normProvider,
                    keyResolver.envVarName(normProvider),
                    "DB_ACTIVE",
                    tested.keyMask(),
                    tested.id(),
                    tested.name(),
                    tested.lastTestStatus(),
                    tested.lastTestMessage(),
                    tested.lastTestedAt());
        }
        String effectiveKey = keyResolver.resolveActiveKey(normProvider, null);
        LocalDateTime now = LocalDateTime.now();
        if (effectiveKey == null || effectiveKey.isBlank()) {
            boolean allRevoked = apiKeys.existsByProvider(normProvider);
            return new ApiKeyRuntimeStatusResponse(
                    normProvider,
                    keyResolver.envVarName(normProvider),
                    allRevoked ? "REVOKED_ALL" : "UNCONFIGURED",
                    allRevoked ? "Đã thu hồi toàn bộ" : "Chưa cấu hình",
                    null,
                    null,
                    "FAILED",
                    allRevoked
                            ? "Mọi khóa của " + keyResolver.envVarName(normProvider) + " đã bị thu hồi."
                            : "Chưa cấu hình " + keyResolver.envVarName(normProvider) + ".",
                    now);
        }
        boolean ok;
        String msg;
        if (ManagedApiKeyResolver.PROVIDER_GEMINI.equals(normProvider)) {
            GeminiClient client = geminiClientProvider.getIfAvailable();
            var probe = client != null ? client.testConnection(effectiveKey)
                    : new GeminiClient.ProbeResult(false, 0, 0, "GeminiClient chưa sẵn sàng");
            ok = probe.success();
            msg = probe.message();
        } else {
            GoogleCloudSpeechClient client = speechClientProvider.getIfAvailable();
            var probe = client != null ? client.testConnection(effectiveKey)
                    : new GoogleCloudSpeechClient.ProbeResult(false, 0, 0, "GoogleCloudSpeechClient chưa sẵn sàng");
            ok = probe.success();
            msg = probe.message();
        }
        return new ApiKeyRuntimeStatusResponse(
                normProvider,
                keyResolver.envVarName(normProvider),
                "ENV_FALLBACK",
                keyResolver.maskSecret(effectiveKey),
                null,
                "Biến môi trường (.env)",
                ok ? "VERIFIED" : "FAILED",
                msg,
                now);
    }

    private boolean isNewestActiveForProvider(ApiKey target) {
        if (!"ACTIVE".equalsIgnoreCase(target.getStatus())
                || ManagedApiKeyResolver.PROVIDER_CUSTOM.equalsIgnoreCase(target.getProvider())) {
            return false;
        }
        return apiKeys.findFirstByProviderAndStatusOrderByCreatedAtDesc(target.getProvider(), "ACTIVE")
                .map(newest -> newest.getId().equals(target.getId()))
                .orElse(false);
    }

    @Override
    @Transactional
    public ApiKeyResponse revokeApiKey(CustomUserDetails actor, String id) {
        requireAdmin(actor);
        ApiKey entity = apiKeys.findById(id).orElseThrow(ResourceNotFoundException::new);
        entity.setStatus("REVOKED");
        entity.setRevokedAt(LocalDateTime.now());
        return toApiKeyResponse(apiKeys.save(entity), null, false);
    }

    @Override
    @Transactional
    public void deleteApiKey(CustomUserDetails actor, String id) {
        requireAdmin(actor);
        ApiKey entity = apiKeys.findById(id).orElseThrow(ResourceNotFoundException::new);
        apiKeys.delete(entity);
    }

    @Override
    public PageResponse<SystemAuditLogResponse> listAuditLogs(
            CustomUserDetails actor, String actorRole, String search, int page, int size) {
        requireAdmin(actor);
        var pageRequest = ApiPage.of(page, size);
        String normalizedRole = (actorRole != null && !actorRole.isBlank() && !"ALL".equalsIgnoreCase(actorRole))
                ? actorRole.trim().toUpperCase(Locale.ROOT)
                : null;
        var logs = normalizedRole != null
                ? auditLogs.findByActorRoleOrderByCreatedAtDesc(normalizedRole, pageRequest)
                : auditLogs.findAllByOrderByCreatedAtDesc(pageRequest);
        if (search == null || search.isBlank()) {
            return PageResponse.from(logs.map(this::toAuditLogResponse));
        }
        String q = search.trim().toLowerCase(Locale.ROOT);
        List<SystemAuditLogResponse> filtered = logs.getContent().stream()
                .map(this::toAuditLogResponse)
                .filter(l -> (l.actorName() != null && l.actorName().toLowerCase(Locale.ROOT).contains(q))
                        || (l.action() != null && l.action().toLowerCase(Locale.ROOT).contains(q))
                        || (l.endpoint() != null && l.endpoint().toLowerCase(Locale.ROOT).contains(q))
                        || (l.details() != null && l.details().toLowerCase(Locale.ROOT).contains(q)))
                .toList();
        return new PageResponse<>(filtered, page, size, filtered.size(), filtered.isEmpty() ? 0 : 1);
    }

    private ApiKeyResponse toApiKeyResponse(ApiKey k, String plainKey, boolean inUse) {
        return new ApiKeyResponse(
                k.getId(),
                k.getName(),
                k.getProvider() != null ? k.getProvider() : ManagedApiKeyResolver.PROVIDER_CUSTOM,
                k.getKeyPrefix(),
                k.getKeyMask(),
                plainKey,
                k.getScope(),
                k.getStatus(),
                inUse,
                k.getLastTestStatus(),
                k.getLastTestMessage(),
                k.getLastTestedAt(),
                k.getCreatedByAdmin() != null ? k.getCreatedByAdmin().getFullName() : "Admin",
                k.getLastUsedAt(),
                k.getRevokedAt(),
                k.getCreatedAt());
    }

    private SystemAuditLogResponse toAuditLogResponse(SystemAuditLog l) {
        return new SystemAuditLogResponse(
                l.getId(),
                l.getActorId(),
                l.getActorRole(),
                l.getActorName(),
                l.getAction(),
                l.getHttpMethod(),
                l.getEndpoint(),
                l.getResourceType(),
                l.getResourceId(),
                l.getDetails(),
                l.getIpAddress(),
                l.getStatusCode(),
                l.getCreatedAt());
    }

    private String generateApiKeySecret() {
        byte[] bytes = new byte[16];
        new SecureRandom().nextBytes(bytes);
        StringBuilder sb = new StringBuilder("cn_live_");
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    @Override
    @Transactional
    public WebsiteSettingResponse getWebsiteSettings(CustomUserDetails actor) {
        requireAdmin(actor);
        WebsiteSetting entity = websiteSettings.findAll().stream()
                .findFirst()
                .orElseGet(() -> websiteSettings.save(new WebsiteSetting()));
        return toWebsiteSettingResponse(entity);
    }

    @Override
    @Transactional
    public WebsiteSettingResponse updateWebsiteSettings(CustomUserDetails actor, WebsiteSettingRequest request) {
        requireAdmin(actor);
        Admin actingAdmin = repository.findById(actor.id()).orElse(null);
        WebsiteSetting entity = websiteSettings.findAll().stream()
                .findFirst()
                .orElseGet(WebsiteSetting::new);
        entity.setSiteName(request.siteName().trim());
        entity.setLanguageTz(request.languageTz().trim());
        entity.setMaintenanceMode(request.maintenanceMode());
        entity.setAutoRefresh(request.autoRefresh());
        entity.setFallAlertPush(request.fallAlertPush());
        entity.setFamilyParallelAlert(request.familyParallelAlert());
        entity.setAutoDispatchCaregiver(request.autoDispatchCaregiver());
        entity.setAiConfidenceThreshold(request.aiConfidenceThreshold().trim());
        entity.setTwoFactorRequired(request.twoFactorRequired());
        entity.setCameraAccessAudit(request.cameraAccessAudit());
        entity.setAnnouncementBanner(request.announcementBanner() != null && !request.announcementBanner().isBlank()
                ? request.announcementBanner().trim()
                : null);
        entity.setUpdatedByAdmin(actingAdmin);
        entity.setUpdatedAt(LocalDateTime.now());
        return toWebsiteSettingResponse(websiteSettings.save(entity));
    }

    @Override
    public List<SystemUpdateResponse> listSystemUpdates(CustomUserDetails actor) {
        requireAdmin(actor);
        return safeList(systemUpdates.findAllByOrderByCreatedAtDesc()).stream()
                .map(this::toSystemUpdateResponse)
                .toList();
    }

    @Override
    @Transactional
    public SystemUpdateResponse createSystemUpdate(CustomUserDetails actor, SystemUpdateCreateRequest request) {
        requireAdmin(actor);
        String env = request.environment() != null && !request.environment().isBlank()
                ? request.environment().trim().toUpperCase(Locale.ROOT)
                : "PRODUCTION";
        if (!List.of("PRODUCTION", "STAGING", "MOBILE", "WATCH").contains(env)) {
            throw new BadRequestException("Môi trường triển khai không hợp lệ");
        }
        SystemUpdate entity = new SystemUpdate();
        entity.setVersionTag(request.versionTag().trim());
        entity.setTitle(request.title().trim());
        entity.setEnvironment(env);
        entity.setChangelog(request.changelog().trim());
        entity.setDeploymentStatus("PENDING");
        return toSystemUpdateResponse(systemUpdates.save(entity));
    }

    @Override
    @Transactional
    public SystemUpdateResponse deploySystemUpdate(CustomUserDetails actor, String id) {
        requireAdmin(actor);
        Admin actingAdmin = repository.findById(actor.id()).orElse(null);
        SystemUpdate entity = systemUpdates.findById(id).orElseThrow(ResourceNotFoundException::new);
        entity.setDeploymentStatus("DEPLOYED");
        entity.setDeployedByAdmin(actingAdmin);
        entity.setDeployedAt(LocalDateTime.now());
        return toSystemUpdateResponse(systemUpdates.save(entity));
    }

    @Override
    @Transactional
    public SystemUpdateResponse rollbackSystemUpdate(CustomUserDetails actor, String id) {
        requireAdmin(actor);
        Admin actingAdmin = repository.findById(actor.id()).orElse(null);
        SystemUpdate entity = systemUpdates.findById(id).orElseThrow(ResourceNotFoundException::new);
        entity.setDeploymentStatus("ROLLED_BACK");
        entity.setDeployedByAdmin(actingAdmin);
        entity.setDeployedAt(LocalDateTime.now());
        return toSystemUpdateResponse(systemUpdates.save(entity));
    }

    private WebsiteSettingResponse toWebsiteSettingResponse(WebsiteSetting w) {
        return new WebsiteSettingResponse(
                w.getId(),
                w.getSiteName(),
                w.getLanguageTz(),
                w.isMaintenanceMode(),
                w.isAutoRefresh(),
                w.isFallAlertPush(),
                w.isFamilyParallelAlert(),
                w.isAutoDispatchCaregiver(),
                w.getAiConfidenceThreshold(),
                w.isTwoFactorRequired(),
                w.isCameraAccessAudit(),
                w.getAnnouncementBanner(),
                w.getUpdatedByAdmin() != null ? w.getUpdatedByAdmin().getFullName() : "Admin",
                w.getUpdatedAt());
    }

    private SystemUpdateResponse toSystemUpdateResponse(SystemUpdate u) {
        return new SystemUpdateResponse(
                u.getId(),
                u.getVersionTag(),
                u.getTitle(),
                u.getEnvironment(),
                u.getChangelog(),
                u.getDeploymentStatus(),
                u.getDeployedByAdmin() != null ? u.getDeployedByAdmin().getFullName() : null,
                u.getDeployedAt(),
                u.getCreatedAt());
    }
}
