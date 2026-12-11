package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.AdminAccountStatusRequest;
import com.carenest.backend.dto.request.AdminCreateAccountRequest;
import com.carenest.backend.dto.request.AdminUpdateAccountRequest;
import com.carenest.backend.dto.request.UpdateRolePermissionRequest;
import com.carenest.backend.dto.response.AdminAccountResponse;
import com.carenest.backend.dto.response.AdminResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.RolePermissionMatrixResponse;
import com.carenest.backend.entity.Admin;
import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Manager;
import com.carenest.backend.entity.RolePermission;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.AdminStatus;
import com.carenest.backend.enums.ElderProfileStatus;
import com.carenest.backend.enums.Gender;
import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.enums.WorkShift;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.AdminRepository;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.EmergencyAlertRepository;
import com.carenest.backend.repository.EmergencyDispatchLogRepository;
import com.carenest.backend.repository.FamilyMemberRepository;
import com.carenest.backend.repository.ManagerRepository;
import com.carenest.backend.repository.MonitoringShiftRepository;
import com.carenest.backend.repository.ProblemSolvingRepository;
import com.carenest.backend.repository.RolePermissionRepository;
import com.carenest.backend.repository.ServiceRequestRepository;
import com.carenest.backend.repository.ShiftHandoverRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.AdminService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
            UserRole.ADMIN,
            UserRole.MANAGER,
            UserRole.STAFF,
            UserRole.FAMILY_MEMBER,
            UserRole.CAREGIVER);

    private final AdminRepository repository;
    private final ManagerRepository managers;
    private final StaffRepository staffs;
    private final FamilyMemberRepository familyMembers;
    private final ElderRepository elders;
    private final CaregiverRepository caregivers;
    private final RolePermissionRepository rolePermissions;
    private final MonitoringShiftRepository monitoringShifts;
    private final EmergencyAlertRepository emergencyAlerts;
    private final ServiceRequestRepository serviceRequests;
    private final ProblemSolvingRepository problemSolvings;
    private final ShiftHandoverRepository shiftHandovers;
    private final EmergencyDispatchLogRepository dispatchLogs;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;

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

        Map<UserRole, List<String>> roleDefaults = loadRoleDefaultPermissionsMap();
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
            managerRows.forEach(m -> all.add(mapManager(m, roleDefaults.get(UserRole.MANAGER))));
        }
        if (role == null || role == UserRole.STAFF) {
            safeList(staffs.findAll()).stream()
                    .filter(s -> !(s.getAccountStatus() == AccountStatus.LOCKED
                            && ARCHIVED_PROMOTED_NOTE.equals(s.getDispatchNotes())
                            && managerPhones.contains(s.getPhone())))
                    .forEach(s -> all.add(mapStaff(s, roleDefaults.get(UserRole.STAFF))));
        }
        if (role == null || role == UserRole.FAMILY_MEMBER) {
            safeList(familyMembers.findAll()).forEach(f -> all.add(mapFamily(f)));
        }
        if (role == null || role == UserRole.ELDER) {
            safeList(elders.findAll()).stream()
                    .filter(e -> e.getFamilyMember() == null && e.getPhone() != null && !e.getPhone().isBlank())
                    .forEach(e -> all.add(mapSoloElder(e)));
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
        String fullName = request.fullName().trim();
        String phone = normalizeAndValidatePhone(request.phone());
        String passwordHash = passwordEncoder.encode(request.password());
        Map<UserRole, List<String>> roleDefaults = loadRoleDefaultPermissionsMap();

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
                manager.setPermissions(toPermissionsJson(request.permissions()));
                manager.setAccountStatus(AccountStatus.ACTIVE);
                yield mapManager(managers.save(manager), roleDefaults.get(UserRole.MANAGER));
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
                staff.setPermissions(toPermissionsJson(request.permissions()));
                staff.setIsOnlineOnDuty(false);
                staff.setAccountStatus(AccountStatus.ACTIVE);
                yield mapStaff(staffs.save(staff), roleDefaults.get(UserRole.STAFF));
            }
            case FAMILY_MEMBER -> {
                if (familyMembers.existsByPhone(phone) || elders.existsByPhone(phone)) {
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
            case ELDER -> {
                if (elders.existsByPhone(phone) || familyMembers.existsByPhone(phone)) {
                    throw new ConflictException();
                }
                Elder elder = new Elder();
                elder.setFamilyMember(null);
                elder.setPhone(phone);
                elder.setPasswordHash(passwordHash);
                elder.setAccountStatus(AccountStatus.ACTIVE);
                elder.setGender(Gender.FEMALE);
                elder.setFullName(ElderServiceImpl.formatElderHonorificName(fullName, Gender.FEMALE));
                elder.setDateOfBirth(LocalDate.of(1950, 1, 1));
                elder.setRelationshipWithFamily(null);
                elder.setHomeAddress("Chưa cập nhật địa chỉ");
                elder.setLocalEmergencyPhone(phone);
                elder.setProfileStatus(ElderProfileStatus.ACTIVE);
                yield mapSoloElder(elders.save(elder));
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
        };
    }

    @Override
    @Transactional
    public AdminAccountResponse updateAccount(
            CustomUserDetails actor, UserRole targetRole, String id, AdminUpdateAccountRequest request) {
        requireAdmin(actor);
        String fullName = request.fullName().trim();
        String phone = normalizeAndValidatePhone(request.phone());
        String newPasswordHash = encodeOptionalPassword(request.password());
        Map<UserRole, List<String>> roleDefaults = loadRoleDefaultPermissionsMap();

        if (request.newRole() != null && request.newRole() != targetRole) {
            return switchStaffManagerRole(actor, targetRole, request.newRole(), id, fullName, phone, newPasswordHash,
                    request, roleDefaults);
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
                if (request.permissions() != null) {
                    manager.setPermissions(toPermissionsJson(request.permissions()));
                }
                yield mapManager(managers.save(manager), roleDefaults.get(UserRole.MANAGER));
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
                if (request.permissions() != null) {
                    staff.setPermissions(toPermissionsJson(request.permissions()));
                }
                yield mapStaff(staffs.save(staff), roleDefaults.get(UserRole.STAFF));
            }
            case FAMILY_MEMBER -> {
                FamilyMember family = familyMembers.findById(id).orElseThrow(ResourceNotFoundException::new);
                if (familyMembers.existsByPhoneAndIdNot(phone, id) || elders.existsByPhone(phone)) {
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
            case ELDER -> {
                Elder elder = elders.findById(id).orElseThrow(ResourceNotFoundException::new);
                if (elders.existsByPhoneAndIdNot(phone, id) || familyMembers.existsByPhone(phone)) {
                    throw new ConflictException();
                }
                elder.setFullName(ElderServiceImpl.formatElderHonorificName(fullName, elder.getGender()));
                elder.setPhone(phone);
                if (newPasswordHash != null) {
                    elder.setPasswordHash(newPasswordHash);
                }
                if (request.status() != null) {
                    elder.setAccountStatus(request.status());
                }
                yield mapSoloElder(elders.save(elder));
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
            AdminUpdateAccountRequest request,
            Map<UserRole, List<String>> roleDefaults) {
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
            manager.setPermissions(toPermissionsJson(request.permissions()));
            return mapManager(managers.save(manager), roleDefaults.get(UserRole.MANAGER));
        }

        if (currentRole == UserRole.MANAGER && nextRole == UserRole.STAFF) {
            Manager manager = managers.findById(id).orElseThrow(ResourceNotFoundException::new);
            OptionalStaffStubCleanup(phone);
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
            staff.setPermissions(toPermissionsJson(request.permissions()));
            staff.setIsOnlineOnDuty(false);
            staff.setAccountStatus(status);
            return mapStaff(staffs.save(staff), roleDefaults.get(UserRole.STAFF));
        }

        throw new BadRequestException("Chỉ hỗ trợ chuyển đổi vai trò giữa Staff trực camera và Manager.");
    }

    private void OptionalStaffStubCleanup(String phone) {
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
        Map<UserRole, List<String>> roleDefaults = loadRoleDefaultPermissionsMap();
        return switch (targetRole) {
            case ADMIN -> {
                Admin admin = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
                admin.setStatus(lock ? AdminStatus.INACTIVE : AdminStatus.ACTIVE);
                yield mapAdmin(repository.save(admin));
            }
            case MANAGER -> {
                Manager manager = managers.findById(id).orElseThrow(ResourceNotFoundException::new);
                manager.setAccountStatus(lock ? AccountStatus.LOCKED : AccountStatus.ACTIVE);
                yield mapManager(managers.save(manager), roleDefaults.get(UserRole.MANAGER));
            }
            case STAFF -> {
                Staff staff = staffs.findById(id).orElseThrow(ResourceNotFoundException::new);
                staff.setAccountStatus(lock ? AccountStatus.LOCKED : AccountStatus.ACTIVE);
                if (lock) {
                    staff.setIsOnlineOnDuty(false);
                }
                yield mapStaff(staffs.save(staff), roleDefaults.get(UserRole.STAFF));
            }
            case FAMILY_MEMBER -> {
                FamilyMember family = familyMembers.findById(id).orElseThrow(ResourceNotFoundException::new);
                family.setAccountStatus(lock ? AccountStatus.LOCKED : AccountStatus.ACTIVE);
                yield mapFamily(familyMembers.save(family));
            }
            case ELDER -> {
                Elder elder = elders.findById(id).orElseThrow(ResourceNotFoundException::new);
                elder.setAccountStatus(lock ? AccountStatus.LOCKED : AccountStatus.ACTIVE);
                yield mapSoloElder(elders.save(elder));
            }
            case CAREGIVER -> {
                Caregiver caregiver = caregivers.findById(id).orElseThrow(ResourceNotFoundException::new);
                caregiver.setAccountStatus(lock ? AccountStatus.LOCKED : AccountStatus.ACTIVE);
                yield mapCaregiver(caregivers.save(caregiver));
            }
        };
    }

    @Override
    public List<RolePermissionMatrixResponse> getRolesPermissions(CustomUserDetails actor) {
        requireAdmin(actor);
        Map<UserRole, RolePermissionMatrixResponse> defaults = defaultRoleMatrixMap();
        Map<UserRole, RolePermission> persisted = new EnumMap<>(UserRole.class);
        for (RolePermission row : safeList(rolePermissions.findAll())) {
            if (row != null && row.getRoleCode() != null) {
                persisted.put(row.getRoleCode(), row);
            }
        }
        List<RolePermissionMatrixResponse> result = new ArrayList<>();
        for (UserRole roleCode : MATRIX_ROLES) {
            RolePermission saved = persisted.get(roleCode);
            if (saved != null) {
                result.add(toRolePermissionResponse(saved));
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
        if (role == UserRole.ADMIN) {
            throw new BadRequestException("Không thể chỉnh sửa hoặc thu hồi quyền quản trị gốc của Admin.");
        }
        RolePermissionMatrixResponse fallback = defaultRoleMatrixMap().get(role);
        Admin actingAdmin = repository.findById(actor.id()).orElse(null);

        List<String> cleanAllowed = cleanStringList(request.allowedPermissions());
        if (cleanAllowed.isEmpty()) {
            throw new BadRequestException("Vai trò phải có ít nhất 1 quyền được cấp phép.");
        }
        List<String> cleanRestricted = cleanStringList(request.restrictedPermissions());

        RolePermission entity = rolePermissions.findByRoleCode(role).orElseGet(RolePermission::new);
        entity.setRoleCode(role);
        entity.setDisplayName(request.displayName().trim());
        entity.setPortal(request.portal() != null && !request.portal().isBlank()
                ? request.portal().trim()
                : (fallback != null ? fallback.portal() : "Web Portal"));
        entity.setSummary(request.summary().trim());
        entity.setAllowedPermissions(objectMapper.valueToTree(cleanAllowed));
        entity.setRestrictedPermissions(objectMapper.valueToTree(cleanRestricted));
        entity.setUpdatedByAdmin(actingAdmin);
        entity.setUpdatedAt(LocalDateTime.now());
        return toRolePermissionResponse(rolePermissions.save(entity));
    }

    private RolePermissionMatrixResponse toRolePermissionResponse(RolePermission entity) {
        return new RolePermissionMatrixResponse(
                entity.getRoleCode(),
                entity.getDisplayName(),
                entity.getPortal(),
                entity.getSummary(),
                fromJsonStringList(entity.getAllowedPermissions()),
                fromJsonStringList(entity.getRestrictedPermissions()),
                entity.getRoleCode() != UserRole.ADMIN,
                entity.getUpdatedAt());
    }

    private Map<UserRole, List<String>> loadRoleDefaultPermissionsMap() {
        Map<UserRole, List<String>> map = new EnumMap<>(UserRole.class);
        defaultRoleMatrixMap().forEach((r, item) -> map.put(r, item.allowedPermissions()));
        for (RolePermission row : safeList(rolePermissions.findAll())) {
            if (row != null && row.getRoleCode() != null) {
                List<String> list = fromJsonStringList(row.getAllowedPermissions());
                if (!list.isEmpty()) {
                    map.put(row.getRoleCode(), list);
                }
            }
        }
        return map;
    }

    private Map<UserRole, RolePermissionMatrixResponse> defaultRoleMatrixMap() {
        Map<UserRole, RolePermissionMatrixResponse> map = new EnumMap<>(UserRole.class);
        map.put(UserRole.ADMIN, new RolePermissionMatrixResponse(
                UserRole.ADMIN,
                "Admin · Quản trị hệ thống",
                "Web Portal",
                "Quản lý tài khoản Staff & Manager cùng toàn hệ thống, cấu hình phân quyền vai trò (UC-43), bảo trì Server & API AI, tiếp nhận Feedback hệ thống/AI.",
                List.of(
                        "Tạo, chỉnh sửa, đổi vai trò và khóa/mở khóa tài khoản Staff & Manager (UC-43)",
                        "Chỉnh sửa ma trận quyền hạn Vai trò & Quyền hạn tài khoản (UC-43)",
                        "Bảo trì Server & Cụm API AI",
                        "Tiếp nhận Feedback về AI & Hệ thống"
                ),
                List.of(
                        "Không tự ý truy cập luồng Camera riêng tư của hộ gia đình",
                        "Không trực tiếp xử lý ca trực SOS thay Staff"
                ),
                false,
                null
        ));
        map.put(UserRole.MANAGER, new RolePermissionMatrixResponse(
                UserRole.MANAGER,
                "Manager · Quản lý hồ sơ & Điều phối",
                "Web Portal",
                "Quản lý & chỉnh sửa hồ sơ/tài khoản Người cao tuổi và liên hệ khẩn cấp (UC-05), điều phối Staff & ca trực, quản lý thiết bị & ngưỡng sinh hiệu, xét duyệt Người chăm sóc.",
                List.of(
                        "Quản lý, tạo mới & chỉnh sửa tài khoản/hồ sơ Người cao tuổi và Liên hệ khẩn cấp (UC-05)",
                        "Quản lý Monitoring Staff & Lập lịch ca trực 3 ca (UC-37)",
                        "Quản lý thiết bị Camera/Watch & cấu hình ngưỡng sinh hiệu (UC-08, UC-13)",
                        "Phê duyệt hồ sơ tuyển dụng Người chăm sóc (UC-07)",
                        "Tiếp nhận Feedback về chất lượng Người chăm sóc"
                ),
                List.of(
                        "Không thay đổi cấu hình bảo trì Server & khóa tài khoản Admin",
                        "Không xem/quản lý biên bản họp ca nội bộ của Staff"
                ),
                true,
                null
        ));
        map.put(UserRole.STAFF, new RolePermissionMatrixResponse(
                UserRole.STAFF,
                "Monitoring Staff · Nhân viên trực Camera",
                "Web Portal",
                "Chuyên trách giám sát Camera & Đồng hồ AI, xử lý sự cố SOS/xác minh giọng nói/gọi 115 và bàn giao biên bản họp ca.",
                List.of(
                        "Giám sát luồng Camera & Cảnh báo SOS từ Đồng hồ AI theo ca trực (UC-16)",
                        "Xác minh giọng nói, điều phối 115 và ghi nhận Problem Solving (UC-17, UC-18, UC-19)",
                        "Lập và xác nhận biên bản họp ca & bàn giao ca trực"
                ),
                List.of(
                        "Không tạo, chỉnh sửa hay xóa hồ sơ Người cao tuổi hoặc Người chăm sóc",
                        "Không truy cập hồ sơ ngoài danh sách hộ gia đình được phân công"
                ),
                true,
                null
        ));
        map.put(UserRole.FAMILY_MEMBER, new RolePermissionMatrixResponse(
                UserRole.FAMILY_MEMBER,
                "User · Người cao tuổi / Thành viên gia đình",
                "Mobile App",
                "Hỗ trợ cả Người cao tuổi sống độc lập tự đăng ký bằng SĐT và Gia đình đăng ký theo dõi cùng Người cao tuổi.",
                List.of(
                        "Đăng ký tài khoản qua SĐT 10 số & xác thực OTP ngẫu nhiên (UC-01)",
                        "Tạo mới & chỉnh sửa hồ sơ Người cao tuổi và SĐT khẩn cấp (UC-05)",
                        "Theo dõi chỉ số sinh tồn, cài đặt AI Companion và đặt lịch Người chăm sóc"
                ),
                List.of(
                        "Không truy cập cổng quản trị Web",
                        "Không xem hồ sơ của người dùng khác"
                ),
                true,
                null
        ));
        map.put(UserRole.CAREGIVER, new RolePermissionMatrixResponse(
                UserRole.CAREGIVER,
                "Caregiver · Đối tác Người chăm sóc",
                "Mobile App",
                "Đăng ký đối tác Người chăm sóc tại nhà qua Mobile, nộp hồ sơ xác minh và nhận ca dịch vụ.",
                List.of(
                        "Đăng ký tài khoản Người chăm sóc qua SĐT 10 số & OTP ngẫu nhiên (UC-01)",
                        "Nộp hồ sơ chuyên môn và giấy tờ xác minh để Manager xét duyệt (UC-06)",
                        "Nhận và thực hiện yêu cầu dịch vụ chăm sóc tại nhà"
                ),
                List.of(
                        "Không truy cập cổng quản trị Web hoặc Camera giám sát gia đình",
                        "Không tạo/chỉnh sửa hồ sơ Người cao tuổi"
                ),
                true,
                null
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
                null, null, e.getCreatedAt(), null, null, null, null, null, null);
    }

    private AdminAccountResponse mapManager(Manager e, List<String> fallbackPermissions) {
        List<String> perms = resolveAccountPermissions(e.getPermissions(), fallbackPermissions);
        return new AdminAccountResponse(e.getId(), UserRole.MANAGER, UserRole.MANAGER, e.getPhone(),
                e.getPhone(), e.getFullName(), e.getAccountStatus().name(),
                e.getAccountStatus() == AccountStatus.LOCKED, null, null, e.getCreatedAt(),
                null, null, null, null, null, perms);
    }

    private AdminAccountResponse mapStaff(Staff e, List<String> fallbackPermissions) {
        List<String> perms = resolveAccountPermissions(e.getPermissions(), fallbackPermissions);
        return new AdminAccountResponse(e.getId(), UserRole.STAFF, UserRole.STAFF, e.getPhone(),
                e.getPhone(), e.getFullName(), e.getAccountStatus().name(),
                e.getAccountStatus() == AccountStatus.LOCKED, e.getWorkShift(), null, e.getCreatedAt(),
                e.getStaffCode(), e.getBackupPhone(), e.getMonitoringZone(), e.getEmergencySkills(),
                e.getMaxConcurrentElders(), perms);
    }

    private AdminAccountResponse mapFamily(FamilyMember e) {
        return new AdminAccountResponse(e.getId(), UserRole.FAMILY_MEMBER, UserRole.FAMILY_MEMBER, e.getPhone(),
                e.getPhone(), e.getFullName(), e.getAccountStatus().name(),
                e.getAccountStatus() == AccountStatus.LOCKED, null, null, e.getCreatedAt());
    }

    private AdminAccountResponse mapSoloElder(Elder e) {
        return new AdminAccountResponse(e.getId(), UserRole.ELDER, UserRole.ELDER, e.getPhone(),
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

    private JsonNode toPermissionsJson(List<String> permissions) {
        if (permissions == null) {
            return null;
        }
        List<String> clean = cleanStringList(permissions);
        if (clean.isEmpty()) {
            return null;
        }
        return objectMapper.valueToTree(clean);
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

    private List<String> resolveAccountPermissions(JsonNode customPermissions, List<String> roleDefaults) {
        List<String> custom = fromJsonStringList(customPermissions);
        if (!custom.isEmpty()) {
            return custom;
        }
        return roleDefaults != null ? roleDefaults : List.of();
    }
}
