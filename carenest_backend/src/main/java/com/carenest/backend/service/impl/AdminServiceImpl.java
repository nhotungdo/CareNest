package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.AdminAccountStatusRequest;
import com.carenest.backend.dto.request.AdminCreateAccountRequest;
import com.carenest.backend.dto.request.AdminUpdateAccountRequest;
import com.carenest.backend.dto.response.AdminAccountResponse;
import com.carenest.backend.dto.response.AdminResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.RolePermissionMatrixResponse;
import com.carenest.backend.entity.Admin;
import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Manager;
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
import com.carenest.backend.repository.FamilyMemberRepository;
import com.carenest.backend.repository.ManagerRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.AdminService;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminServiceImpl implements AdminService {
    private static final Pattern PHONE_PATTERN = Pattern.compile("^0\\d{9}$");

    private final AdminRepository repository;
    private final ManagerRepository managers;
    private final StaffRepository staffs;
    private final FamilyMemberRepository familyMembers;
    private final ElderRepository elders;
    private final CaregiverRepository caregivers;
    private final PasswordEncoder passwordEncoder;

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

        List<AdminAccountResponse> all = new ArrayList<>();
        if (role == null || role == UserRole.ADMIN) {
            repository.findAll().forEach(a -> all.add(mapAdmin(a)));
        }
        if (role == null || role == UserRole.MANAGER) {
            managers.findAll().forEach(m -> all.add(mapManager(m)));
        }
        if (role == null || role == UserRole.STAFF) {
            staffs.findAll().forEach(s -> all.add(mapStaff(s)));
        }
        if (role == null || role == UserRole.FAMILY_MEMBER) {
            familyMembers.findAll().forEach(f -> all.add(mapFamily(f)));
        }
        if (role == null || role == UserRole.ELDER) {
            elders.findAll().stream()
                    .filter(e -> e.getPhone() != null && e.getPasswordHash() != null)
                    .forEach(e -> all.add(mapSoloElder(e)));
        }
        if (role == null || role == UserRole.CAREGIVER) {
            caregivers.findAll().forEach(c -> all.add(mapCaregiver(c)));
        }

        String q = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        List<AdminAccountResponse> filtered = all.stream()
                .filter(item -> q.isEmpty() || matchesSearch(item, q))
                .sorted(Comparator.comparing(AdminAccountResponse::createdAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        int total = filtered.size();
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / size);
        int from = Math.min(page * size, total);
        int to = Math.min(from + size, total);
        return new PageResponse<>(filtered.subList(from, to), page, size, total, totalPages);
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
        String email = normalizeEmail(request.email());
        String phone = normalizeAndValidateOptionalPhone(request.phone());
        String passwordHash = passwordEncoder.encode(request.password());

        return switch (request.role()) {
            case ADMIN -> {
                if (email == null) {
                    throw new BadRequestException();
                }
                if (repository.existsByEmail(email) || (phone != null && repository.existsByPhone(phone))) {
                    throw new ConflictException();
                }
                Admin admin = new Admin();
                admin.setEmail(email);
                admin.setFullName(fullName);
                admin.setPhone(phone);
                admin.setPasswordHash(passwordHash);
                admin.setStatus(AdminStatus.ACTIVE);
                yield mapAdmin(repository.save(admin));
            }
            case MANAGER -> {
                if (email == null || phone == null) {
                    throw new BadRequestException();
                }
                if (managers.existsByEmail(email) || managers.existsByPhone(phone)) {
                    throw new ConflictException();
                }
                Manager manager = new Manager();
                manager.setCreatedByAdmin(actingAdmin);
                manager.setEmail(email);
                manager.setPhone(phone);
                manager.setFullName(fullName);
                manager.setPasswordHash(passwordHash);
                manager.setAccountStatus(AccountStatus.ACTIVE);
                yield mapManager(managers.save(manager));
            }
            case STAFF -> {
                if (email == null || phone == null) {
                    throw new BadRequestException();
                }
                if (staffs.existsByEmail(email) || staffs.existsByPhone(phone)) {
                    throw new ConflictException();
                }
                Staff staff = new Staff();
                staff.setCreatedByAdmin(actingAdmin);
                staff.setEmail(email);
                staff.setPhone(phone);
                staff.setFullName(fullName);
                staff.setPasswordHash(passwordHash);
                staff.setWorkShift(request.workShift() != null ? request.workShift() : WorkShift.MORNING);
                staff.setIsOnlineOnDuty(false);
                staff.setAccountStatus(AccountStatus.ACTIVE);
                yield mapStaff(staffs.save(staff));
            }
            case FAMILY_MEMBER -> {
                if (phone == null) {
                    throw new BadRequestException();
                }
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
                if (phone == null) {
                    throw new BadRequestException();
                }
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
                if (phone == null) {
                    throw new BadRequestException();
                }
                if (caregivers.existsByPhone(phone) || (email != null && caregivers.existsByEmail(email))) {
                    throw new ConflictException();
                }
                Caregiver caregiver = new Caregiver();
                caregiver.setPhone(phone);
                caregiver.setEmail(email);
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
        String email = normalizeEmail(request.email());
        String phone = normalizeAndValidateOptionalPhone(request.phone());

        return switch (targetRole) {
            case ADMIN -> {
                Admin admin = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
                if (email == null) {
                    throw new BadRequestException();
                }
                if (repository.existsByEmailAndIdNot(email, id)
                        || (phone != null && repository.existsByPhoneAndIdNot(phone, id))) {
                    throw new ConflictException();
                }
                admin.setFullName(fullName);
                admin.setEmail(email);
                admin.setPhone(phone);
                yield mapAdmin(repository.save(admin));
            }
            case MANAGER -> {
                Manager manager = managers.findById(id).orElseThrow(ResourceNotFoundException::new);
                if (email == null || phone == null) {
                    throw new BadRequestException();
                }
                if (managers.existsByEmailAndIdNot(email, id) || managers.existsByPhoneAndIdNot(phone, id)) {
                    throw new ConflictException();
                }
                manager.setFullName(fullName);
                manager.setEmail(email);
                manager.setPhone(phone);
                yield mapManager(managers.save(manager));
            }
            case STAFF -> {
                Staff staff = staffs.findById(id).orElseThrow(ResourceNotFoundException::new);
                if (email == null || phone == null) {
                    throw new BadRequestException();
                }
                if (staffs.existsByEmailAndIdNot(email, id) || staffs.existsByPhoneAndIdNot(phone, id)) {
                    throw new ConflictException();
                }
                staff.setFullName(fullName);
                staff.setEmail(email);
                staff.setPhone(phone);
                if (request.workShift() != null) {
                    staff.setWorkShift(request.workShift());
                }
                yield mapStaff(staffs.save(staff));
            }
            case FAMILY_MEMBER -> {
                FamilyMember family = familyMembers.findById(id).orElseThrow(ResourceNotFoundException::new);
                if (phone == null) {
                    throw new BadRequestException();
                }
                if (familyMembers.existsByPhoneAndIdNot(phone, id) || elders.existsByPhone(phone)) {
                    throw new ConflictException();
                }
                family.setFullName(fullName);
                family.setPhone(phone);
                yield mapFamily(familyMembers.save(family));
            }
            case ELDER -> {
                Elder elder = elders.findById(id).orElseThrow(ResourceNotFoundException::new);
                if (phone == null) {
                    throw new BadRequestException();
                }
                if (elders.existsByPhoneAndIdNot(phone, id) || familyMembers.existsByPhone(phone)) {
                    throw new ConflictException();
                }
                elder.setFullName(ElderServiceImpl.formatElderHonorificName(fullName, elder.getGender()));
                elder.setPhone(phone);
                yield mapSoloElder(elders.save(elder));
            }
            case CAREGIVER -> {
                Caregiver caregiver = caregivers.findById(id).orElseThrow(ResourceNotFoundException::new);
                if (phone == null) {
                    throw new BadRequestException();
                }
                if (caregivers.existsByPhoneAndIdNot(phone, id)
                        || (email != null && caregivers.existsByEmailAndIdNot(email, id))) {
                    throw new ConflictException();
                }
                caregiver.setFullName(fullName);
                caregiver.setPhone(phone);
                caregiver.setEmail(email);
                yield mapCaregiver(caregivers.save(caregiver));
            }
        };
    }

    @Override
    @Transactional
    public AdminAccountResponse updateAccountStatus(
            CustomUserDetails actor, UserRole targetRole, String id, AdminAccountStatusRequest request) {
        requireAdmin(actor);
        boolean lock = Boolean.TRUE.equals(request.locked());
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
                yield mapStaff(staffs.save(staff));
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
        return List.of(
                new RolePermissionMatrixResponse(
                        UserRole.ADMIN,
                        "Admin · Quản trị hệ thống",
                        "Web Portal",
                        "Quản lý toàn bộ tài khoản trên hệ thống, bảo trì Server & API AI, tiếp nhận Feedback hệ thống/AI.",
                        List.of(
                                "Tạo, chỉnh sửa, khóa/mở khóa tài khoản hệ thống (UC-43)",
                                "Xem ma trận phân quyền hệ thống",
                                "Bảo trì Server & Cụm API AI",
                                "Tiếp nhận Feedback về AI & Hệ thống"
                        ),
                        List.of(
                                "Không tự ý truy cập luồng Camera riêng tư của hộ gia đình",
                                "Không tạo/chỉnh sửa hồ sơ y tế người cao tuổi"
                        )
                ),
                new RolePermissionMatrixResponse(
                        UserRole.MANAGER,
                        "Manager · Quản lý hồ sơ & Điều phối",
                        "Web Portal",
                        "Quản lý hồ sơ chung (Người cao tuổi & Người chăm sóc), duyệt Người chăm sóc, phân công Staff trực camera và cập nhật SĐT liên hệ khẩn cấp.",
                        List.of(
                                "Xem danh sách hồ sơ Người cao tuổi & Người chăm sóc (UC-05)",
                                "Cập nhật SĐT khẩn cấp (Emergency Contact) & gán Staff trực camera",
                                "Phê duyệt hồ sơ tuyển dụng Người chăm sóc (Caregiver)",
                                "Tiếp nhận Feedback về chất lượng Người chăm sóc"
                        ),
                        List.of(
                                "Không tạo mới hồ sơ Người cao tuổi (do Người cao tuổi / Gia đình tạo trên Mobile)",
                                "Không phê duyệt/cấp tài khoản Staff (do Admin cấp)"
                        )
                ),
                new RolePermissionMatrixResponse(
                        UserRole.STAFF,
                        "Monitoring Staff · Nhân viên trực Camera",
                        "Web Portal",
                        "Chỉ chuyên trách giám sát Camera & Đồng hồ AI, xử lý sự cố (Problem Solving) và gọi SĐT khẩn cấp đã lưu.",
                        List.of(
                                "Giám sát luồng Camera & Cảnh báo SOS từ Đồng hồ AI theo ca trực",
                                "Ghi nhận xử lý sự cố (Problem Solving)",
                                "Xem chỉ đọc thông tin y tế khẩn & gọi SĐT khẩn cấp đã lưu (UC-05)"
                        ),
                        List.of(
                                "Không tạo, chỉnh sửa hay xóa bất kỳ hồ sơ Người cao tuổi hoặc Người chăm sóc nào",
                                "Không truy cập hồ sơ ngoài danh sách hộ gia đình được phân công"
                        )
                ),
                new RolePermissionMatrixResponse(
                        UserRole.FAMILY_MEMBER,
                        "User · Người cao tuổi / Thành viên gia đình",
                        "Mobile App",
                        "Hỗ trợ cả Người cao tuổi cô đơn tự đăng ký bằng SĐT riêng (đặt dịch vụ trực tiếp không cần duyệt) và Gia đình đăng ký theo dõi cùng Người cao tuổi.",
                        List.of(
                                "Đăng ký tài khoản qua SĐT 10 số & xác thực OTP ngẫu nhiên (UC-01)",
                                "Tạo mới & chỉnh sửa hồ sơ Người cao tuổi và SĐT khẩn cấp (UC-05)",
                                "Theo dõi chỉ số sinh tồn, cảnh báo và đặt lịch Người chăm sóc"
                        ),
                        List.of(
                                "Không truy cập cổng quản trị Web",
                                "Không xem hồ sơ của người dùng khác"
                        )
                ),
                new RolePermissionMatrixResponse(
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
                        )
                )
        );
    }

    private void requireAdmin(CustomUserDetails actor) {
        if (actor == null || actor.role() != UserRole.ADMIN) {
            throw new ForbiddenException();
        }
    }

    private boolean matchesSearch(AdminAccountResponse item, String q) {
        return contains(item.fullName(), q)
                || contains(item.email(), q)
                || contains(item.phone(), q)
                || contains(item.role().name(), q);
    }

    private boolean contains(String value, String q) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(q);
    }

    private AdminAccountResponse mapAdmin(Admin e) {
        return new AdminAccountResponse(e.getId(), UserRole.ADMIN, e.getEmail(),
                e.getPhone(), e.getFullName(), e.getStatus().name(), e.getStatus() == AdminStatus.INACTIVE,
                null, null, e.getCreatedAt());
    }

    private AdminAccountResponse mapManager(Manager e) {
        return new AdminAccountResponse(e.getId(), UserRole.MANAGER, e.getEmail(),
                e.getPhone(), e.getFullName(), e.getAccountStatus().name(),
                e.getAccountStatus() == AccountStatus.LOCKED, null, null, e.getCreatedAt());
    }

    private AdminAccountResponse mapStaff(Staff e) {
        return new AdminAccountResponse(e.getId(), UserRole.STAFF, e.getEmail(),
                e.getPhone(), e.getFullName(), e.getAccountStatus().name(),
                e.getAccountStatus() == AccountStatus.LOCKED, e.getWorkShift(), null, e.getCreatedAt());
    }

    private AdminAccountResponse mapFamily(FamilyMember e) {
        return new AdminAccountResponse(e.getId(), UserRole.FAMILY_MEMBER, null,
                e.getPhone(), e.getFullName(), e.getAccountStatus().name(),
                e.getAccountStatus() == AccountStatus.LOCKED, null, null, e.getCreatedAt());
    }

    private AdminAccountResponse mapSoloElder(Elder e) {
        return new AdminAccountResponse(e.getId(), UserRole.ELDER, null,
                e.getPhone(), e.getFullName(), e.getAccountStatus().name(),
                e.getAccountStatus() == AccountStatus.LOCKED, null, null, e.getCreatedAt());
    }

    private AdminAccountResponse mapCaregiver(Caregiver e) {
        return new AdminAccountResponse(e.getId(), UserRole.CAREGIVER, e.getEmail(),
                e.getPhone(), e.getFullName(), e.getAccountStatus().name(),
                e.getAccountStatus() == AccountStatus.LOCKED, null, e.getRecruitmentStatus(), e.getCreatedAt());
    }

    private AdminResponse toResponse(Admin entity) {
        return new AdminResponse(
                entity.getId(),
                entity.getEmail(),
                entity.getFullName(),
                entity.getPhone(),
                entity.getStatus(),
                entity.getCreatedAt());
    }

    private String normalizeEmail(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return raw.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeAndValidateOptionalPhone(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (!PHONE_PATTERN.matcher(trimmed).matches()) {
            throw new BadRequestException();
        }
        return trimmed;
    }
}
