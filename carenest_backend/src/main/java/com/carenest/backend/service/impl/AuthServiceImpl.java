package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.AutoLoginRequest;
import com.carenest.backend.dto.request.ForgotPasswordOtpRequest;
import com.carenest.backend.dto.request.LoginOtpSendRequest;
import com.carenest.backend.dto.request.LoginOtpVerifyRequest;
import com.carenest.backend.dto.request.LoginRequest;
import com.carenest.backend.dto.request.OtpSendRequest;
import com.carenest.backend.dto.request.OtpVerifyRequest;
import com.carenest.backend.dto.request.RegisterRequest;
import com.carenest.backend.dto.request.ResetPasswordRequest;
import com.carenest.backend.dto.request.WatchLoginRequest;
import com.carenest.backend.dto.response.AuthResponse;
import com.carenest.backend.dto.response.CurrentAccountResponse;
import com.carenest.backend.dto.response.MyPermissionsResponse;
import com.carenest.backend.dto.response.OtpSendResponse;
import com.carenest.backend.entity.Admin;
import com.carenest.backend.entity.AuthTokenRevocation;
import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Manager;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.ElderProfileStatus;
import com.carenest.backend.enums.Gender;
import com.carenest.backend.enums.LoginMethod;
import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.exception.TooManyRequestsException;
import com.carenest.backend.exception.UnauthorizedException;
import com.carenest.backend.repository.AdminRepository;
import com.carenest.backend.repository.AuthTokenRevocationRepository;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.FamilyMemberRepository;
import com.carenest.backend.repository.ManagerRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.CustomUserDetailsService;
import com.carenest.backend.security.JwtTokenProvider;
import com.carenest.backend.security.VietnameseNameValidator;
import com.carenest.backend.service.AuthService;
import com.carenest.backend.service.StaffAttendanceService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {
    private static final int OTP_TTL_SECONDS = 300;
    private static final int MAX_FAILED_LOGIN_ATTEMPTS = 5;
    private static final Duration LOGIN_LOCKOUT_DURATION = Duration.ofMinutes(15);
    private static final long PERSISTENT_SESSION_EXPIRATION_MS = 0L;
    private static final SecureRandom OTP_RANDOM = new SecureRandom();
    private static final Pattern PHONE_PATTERN = Pattern.compile("^0\\d{9}$");

    private final Map<String, OtpRecord> otpStore = new ConcurrentHashMap<>();
    private final Map<String, OtpRecord> forgotOtpStore = new ConcurrentHashMap<>();
    private final Map<String, LoginOtpRecord> loginOtpStore = new ConcurrentHashMap<>();
    private final Map<String, FailedLoginAttempt> failedLogins = new ConcurrentHashMap<>();
    private volatile String dummyPasswordHash;

    private final AuthenticationManager authentication;
    private final JwtTokenProvider tokens;
    private final CustomUserDetailsService userDetailsService;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;
    private final AdminRepository admins;
    private final StaffRepository staffs;
    private final ManagerRepository managers;
    private final FamilyMemberRepository familyMembers;
    private final CaregiverRepository caregivers;
    private final ElderRepository elders;
    private final CareLocationStore careLocations;
    private final AdminServiceImpl adminService;

    @Autowired(required = false)
    private StaffAttendanceService staffAttendanceService;

    @Autowired(required = false)
    private AuthTokenRevocationRepository tokenRevocations;

    private record ResolvedIdentifier(LoginMethod method, String value) {
    }

    private record OtpRecord(String code, UserRole accountType, Instant expiresAt, boolean verified) {
    }

    private record LoginOtpRecord(
            String code,
            String accountId,
            UserRole role,
            LoginMethod method,
            String identifier,
            Instant expiresAt) {
    }

    private record FailedLoginAttempt(int failures, Instant windowEndsAt) {
    }

    @Override
    @Transactional
    public AuthResponse login(LoginRequest request) {
        ResolvedIdentifier resolved = resolveAndValidateIdentifier(request.identifier(), request.loginMethod());
        String attemptKey = attemptKey(request.accountType().name(), resolved.value());
        assertNotRateLimited(attemptKey);

        CustomUserDetails principal = authenticateForRole(
                request.accountType(), resolved, request.password(), attemptKey);
        recordStaffLoginCheckIn(principal);
        long ttl = Boolean.TRUE.equals(request.rememberMe())
                ? PERSISTENT_SESSION_EXPIRATION_MS
                : tokens.expirationMs();
        return issueAuthResponse(principal, ttl);
    }

    @Override
    @Transactional
    public AuthResponse autoLogin(AutoLoginRequest request) {
        ResolvedIdentifier resolved = resolveAndValidateIdentifier(request.identifier(), request.loginMethod());
        String scope = normalizeScope(request.channel());
        String attemptKey = attemptKey(scope, resolved.value());
        assertNotRateLimited(attemptKey);

        try {
            CustomUserDetails principal = authenticateAcrossCandidates(
                    resolved, request.password(), request.channel());
            failedLogins.remove(attemptKey);
            recordStaffLoginCheckIn(principal);
            long ttl = shouldIssuePersistentToken(request.rememberMe(), request.channel())
                    ? PERSISTENT_SESSION_EXPIRATION_MS
                    : tokens.expirationMs();
            return issueAuthResponse(principal, ttl);
        } catch (UnauthorizedException ex) {
            recordFailedLogin(attemptKey);
            throw ex;
        }
    }

    /**
     * Đăng nhập nhanh trên đồng hồ Wear OS chỉ bằng SĐT Người cao tuổi (chỉ chấp
     * nhận vai trò ELDER).
     */
    @Override
    @Transactional(readOnly = true)
    public AuthResponse watchLogin(WatchLoginRequest request) {
        String phone = validateStrictPhone(request.phone());
        String attemptKey = attemptKey("WATCH_ELDER", phone);
        assertNotRateLimited(attemptKey);
        Optional<Elder> byOwnPhone = elders.findByPhone(phone);
        Elder elder = byOwnPhone.orElseGet(() -> findWatchFallbackElder(phone));
        if (elder == null || elder.getAccountStatus() != AccountStatus.ACTIVE) {
            recordFailedLogin(attemptKey);
            throw new UnauthorizedException();
        }
        String identifier = hasText(elder.getPhone()) ? elder.getPhone() : phone;
        CustomUserDetails user = new CustomUserDetails(
                elder.getId(),
                identifier,
                UserRole.ELDER,
                true,
                false,
                "",
                elder.getFullName());
        user.eraseCredentials();
        failedLogins.remove(attemptKey);
        return issueAuthResponse(user, PERSISTENT_SESSION_EXPIRATION_MS);
    }

    /**
     * Fallback khi đăng nhập đồng hồ: nếu chưa có hồ sơ nào gắn trực tiếp `elders.phone`,
     * tìm hồ sơ Người cao tuổi đang ACTIVE chưa có `elders.phone` thông qua `guardian.phone`
     * hoặc `elders.local_emergency_phone`.
     */
    private Elder findWatchFallbackElder(String phone) {
        FamilyMember guardian = familyMembers.findByPhone(phone).orElse(null);
        if (guardian != null && guardian.getAccountStatus() == AccountStatus.ACTIVE) {
            List<Elder> guardianElders = elders.findAllByGuardianId(guardian.getId());
            if (guardianElders != null) {
                Optional<Elder> matched = guardianElders.stream()
                        .filter(e -> e.getAccountStatus() == AccountStatus.ACTIVE && !hasText(e.getPhone()))
                        .findFirst();
                if (matched.isPresent()) {
                    return matched.get();
                }
            }
        }
        List<Elder> byEmergencyPhone = elders.findAllByLocalEmergencyPhoneOrderByCreatedAtDesc(phone);
        if (byEmergencyPhone != null) {
            return byEmergencyPhone.stream()
                    .filter(e -> e.getAccountStatus() == AccountStatus.ACTIVE && !hasText(e.getPhone()))
                    .findFirst()
                    .orElse(null);
        }
        return null;
    }

    @Override
    @Transactional(readOnly = true)
    public OtpSendResponse sendLoginOtp(LoginOtpSendRequest request) {
        ResolvedIdentifier resolved = resolveAndValidateIdentifier(request.identifier(), request.loginMethod());
        String scope = request.accountType() != null
                ? request.accountType().name()
                : normalizeScope(request.channel());
        String attemptKey = attemptKey(scope, resolved.value());
        assertNotRateLimited(attemptKey);

        CustomUserDetails principal;
        if (request.accountType() != null) {
            principal = authenticateForRole(request.accountType(), resolved, request.password(), attemptKey);
        } else {
            try {
                principal = authenticateAcrossCandidates(resolved, request.password(), request.channel());
                failedLogins.remove(attemptKey);
            } catch (UnauthorizedException ex) {
                recordFailedLogin(attemptKey);
                throw ex;
            }
        }

        pruneExpiredState();
        String otpCode = generateSixDigitOtp();
        String otpKey = loginOtpKey(scope, resolved.method(), resolved.value());
        loginOtpStore.put(otpKey, new LoginOtpRecord(
                otpCode,
                principal.id(),
                principal.role(),
                resolved.method(),
                resolved.value(),
                Instant.now().plusSeconds(OTP_TTL_SECONDS)));

        String channelLabel = request.channel() != null && !request.channel().isBlank()
                ? request.channel().trim().toUpperCase(Locale.ROOT)
                : "SYSTEM";
        logOtpToVsCodeTerminal(
                "XAC THUC DANG NHAP (" + channelLabel + ")",
                resolved.value(),
                roleDisplayName(principal.role()),
                otpCode);

        return new OtpSendResponse(
                resolved.value(),
                OTP_TTL_SECONDS,
                "Mã OTP đăng nhập 6 số ngẫu nhiên đã được gửi về Terminal Visual Studio Code.");
    }

    @Override
    @Transactional
    public AuthResponse verifyLoginOtp(LoginOtpVerifyRequest request) {
        ResolvedIdentifier resolved = resolveAndValidateIdentifier(request.identifier(), request.loginMethod());
        String scope = request.accountType() != null
                ? request.accountType().name()
                : normalizeScope(request.channel());
        String otpAttemptKey = attemptKey("OTP:" + scope, resolved.value());
        assertNotRateLimited(otpAttemptKey);

        String otpKey = loginOtpKey(scope, resolved.method(), resolved.value());
        LoginOtpRecord record = loginOtpStore.get(otpKey);
        String submitted = request.otpCode().trim();
        if (record == null
                || Instant.now().isAfter(record.expiresAt())
                || (request.accountType() != null && record.role() != request.accountType())
                || !record.code().equals(submitted)) {
            recordFailedLogin(otpAttemptKey);
            throw new BadRequestException();
        }

        loginOtpStore.remove(otpKey);
        failedLogins.remove(otpAttemptKey);

        CustomUserDetails principal = userDetailsService.findActiveUser(record.accountId(), record.role())
                .orElseThrow(UnauthorizedException::new);
        recordStaffLoginCheckIn(principal);

        long ttl = shouldIssuePersistentToken(request.rememberMe(), request.channel())
                ? PERSISTENT_SESSION_EXPIRATION_MS
                : tokens.expirationMs();
        return issueAuthResponse(principal, ttl);
    }

    @Override
    @Transactional(readOnly = true)
    public OtpSendResponse sendOtp(OtpSendRequest request) {
        if (!isUserAccountRole(request.accountType())
                && request.accountType() != UserRole.ELDER
                && request.accountType() != UserRole.CAREGIVER) {
            throw new ForbiddenException();
        }
        String phone = validateStrictPhone(request.phone());
        boolean exists;
        if (request.accountType() == UserRole.ELDER) {
            exists = elders.existsByPhone(phone) || familyMembers.existsByPhone(phone);
        } else if (isUserAccountRole(request.accountType())) {
            exists = familyMembers.existsByPhone(phone)
                    || elders.findByPhone(phone).map(e -> hasText(e.getPasswordHash())).orElse(false);
        } else {
            exists = caregivers.existsByPhone(phone);
        }
        if (exists) {
            throw new ConflictException();
        }

        pruneExpiredState();
        String otpCode = generateSixDigitOtp();
        otpStore.put(phone, new OtpRecord(
                otpCode,
                request.accountType(),
                Instant.now().plusSeconds(OTP_TTL_SECONDS),
                false));

        logOtpToVsCodeTerminal(
                "XAC THUC DANG KY TAI KHOAN (MOBILE)",
                phone,
                roleDisplayName(request.accountType()),
                otpCode);

        return new OtpSendResponse(
                phone,
                OTP_TTL_SECONDS,
                "Mã xác minh OTP đăng ký 6 số đã được gửi về Terminal Visual Studio Code.");
    }

    @Override
    public boolean verifyOtp(OtpVerifyRequest request) {
        String phone = validateStrictPhone(request.phone());
        String submitted = request.otpCode().trim();
        OtpRecord record = otpStore.get(phone);
        if (record == null || Instant.now().isAfter(record.expiresAt()) || !record.code().equals(submitted)) {
            throw new BadRequestException();
        }
        otpStore.put(phone, new OtpRecord(record.code(), record.accountType(), record.expiresAt(), true));
        return true;
    }

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (!isUserAccountRole(request.accountType())
                && request.accountType() != UserRole.ELDER
                && request.accountType() != UserRole.CAREGIVER) {
            throw new ForbiddenException();
        }
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BadRequestException();
        }

        String phone = validateStrictPhone(request.phone());

        // Mandatory random OTP validation & single-use consumption
        if (request.otpCode() == null || request.otpCode().isBlank()) {
            throw new BadRequestException();
        }
        OtpRecord record = otpStore.get(phone);
        if (record == null
                || Instant.now().isAfter(record.expiresAt())
                || !isCompatibleOtpRole(record.accountType(), request.accountType())
                || !record.code().equals(request.otpCode().trim())) {
            throw new BadRequestException();
        }
        otpStore.remove(phone);

        if (request.accountType() == UserRole.ELDER) {
            if (elders.existsByPhone(phone) || familyMembers.existsByPhone(phone)) {
                throw new ConflictException();
            }
            String rawElderName = VietnameseNameValidator.normalizeAndValidate(
                    hasText(request.elderFullName()) ? request.elderFullName() : request.fullName(),
                    "Họ và tên Người cao tuổi");
            Gender elderGender = request.elderGender() != null ? request.elderGender() : Gender.FEMALE;
            String formattedElderName = ElderServiceImpl.formatElderHonorificName(rawElderName, elderGender);

            LocalDate dob;
            if (request.elderDateOfBirth() != null) {
                dob = request.elderDateOfBirth();
            } else if (request.elderAge() != null) {
                dob = LocalDate.now().minusYears(request.elderAge());
            } else {
                dob = LocalDate.of(1950, 1, 1);
            }

            String emergencyPhone = hasText(request.localEmergencyPhone())
                    ? request.localEmergencyPhone().replaceAll("\\s+", "").trim()
                    : phone;

            Elder existingUnclaimed = ElderServiceImpl.findExistingMatch(elders, rawElderName, dob)
                    .filter(existing -> !hasText(existing.getPasswordHash()) && !hasText(existing.getPhone()))
                    .orElse(null);

            Elder targetElder;
            if (existingUnclaimed != null) {
                targetElder = existingUnclaimed;
                ElderServiceImpl.mergeRegistrationDetailsIntoExistingElder(
                        targetElder,
                        request.elderHomeAddress(),
                        request.elderMedicalHistoryNotes(),
                        emergencyPhone);
            } else {
                targetElder = new Elder();
                managers.findFirstByAccountStatusOrderByCreatedAtAscIdAsc(AccountStatus.ACTIVE)
                        .ifPresent(targetElder::setManagedByManager);
                targetElder.setFullName(formattedElderName);
                targetElder.setDateOfBirth(dob);
                targetElder.setGender(elderGender);
                targetElder.setRelationshipWithFamily(null);
                targetElder.setHomeAddress(nonBlankOrDefault(request.elderHomeAddress(), "Chưa cập nhật địa chỉ"));
                if (hasText(request.elderMedicalHistoryNotes())) {
                    targetElder.setMedicalHistoryNotes(request.elderMedicalHistoryNotes().trim());
                }
                targetElder.setLocalEmergencyPhone(emergencyPhone);
                targetElder.setProfileStatus(ElderProfileStatus.ACTIVE);
            }
            targetElder.setPhone(phone);
            targetElder.setPasswordHash(passwordEncoder.encode(request.password()));
            targetElder.setAccountStatus(AccountStatus.ACTIVE);
            if (targetElder.getManagedByManager() == null) {
                managers.findFirstByAccountStatusOrderByCreatedAtAscIdAsc(AccountStatus.ACTIVE)
                        .ifPresent(targetElder::setManagedByManager);
            }

            Elder savedElder = elders.save(targetElder);
            if (request.elderHomePoint() != null && hasText(request.elderHomeAddress())) {
                careLocations.save(CareLocationStore.HOME, savedElder.getId(),
                        savedElder.getHomeAddress(), request.elderHomePoint());
            }

            CustomUserDetails principal = new CustomUserDetails(
                    savedElder.getId(), savedElder.getPhone(), UserRole.ELDER,
                    true, false, null, savedElder.getFullName());
            return issueAuthResponse(principal, PERSISTENT_SESSION_EXPIRATION_MS);
        }

        String primaryFullName = VietnameseNameValidator.normalizeAndValidate(
                request.fullName(), "Họ và tên Người giám hộ");

        if (isUserAccountRole(request.accountType())) {
            if (familyMembers.existsByPhone(phone)) {
                throw new ConflictException();
            }

            boolean hasSecondaryInput = hasText(request.secondaryGuardianName())
                    || hasText(request.secondaryGuardianPhone())
                    || hasText(request.secondaryGuardianPassword());
            String secondaryName = null;
            String secondaryPhone = null;
            String secondaryPassword = null;
            if (hasSecondaryInput) {
                if (!hasText(request.secondaryGuardianName())
                        || !hasText(request.secondaryGuardianPhone())
                        || !hasText(request.secondaryGuardianPassword())) {
                    throw new BadRequestException(
                            "Vui lòng nhập đầy đủ họ tên, số điện thoại và mật khẩu cho Người giám hộ thứ 2");
                }
                secondaryName = VietnameseNameValidator.normalizeAndValidate(
                        request.secondaryGuardianName(), "Họ và tên Người giám hộ thứ 2");
                secondaryPhone = validateStrictPhone(
                        request.secondaryGuardianPhone().replaceAll("\\s+", ""));
                if (secondaryPhone.equals(phone)) {
                    throw new BadRequestException(
                            "Số điện thoại Người giám hộ thứ 2 không được trùng với Người giám hộ chính");
                }
                if (familyMembers.existsByPhone(secondaryPhone)) {
                    throw new ConflictException(
                            "Số điện thoại Người giám hộ thứ 2 đã được đăng ký");
                }
                secondaryPassword = request.secondaryGuardianPassword();
                if (secondaryPassword.length() < 8
                        || secondaryPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
                    throw new BadRequestException(
                            "Mật khẩu Người giám hộ thứ 2 phải từ 8 đến 72 ký tự");
                }
            }

            FamilyMember account = new FamilyMember();
            account.setFullName(primaryFullName);
            account.setPhone(phone);
            account.setPasswordHash(passwordEncoder.encode(request.password()));
            account.setAccountStatus(AccountStatus.ACTIVE);
            FamilyMember savedFamily = familyMembers.save(account);

            FamilyMember savedSecondary = null;
            if (hasSecondaryInput) {
                FamilyMember secondary = new FamilyMember();
                secondary.setFullName(secondaryName);
                secondary.setPhone(secondaryPhone);
                secondary.setPasswordHash(passwordEncoder.encode(secondaryPassword));
                secondary.setAccountStatus(AccountStatus.ACTIVE);
                savedSecondary = familyMembers.save(secondary);
            }

            if ((request.elderFullName() != null && !request.elderFullName().isBlank())
                    || (request.elderHomeAddress() != null && !request.elderHomeAddress().isBlank())) {
                Gender elderGender = request.elderGender() != null ? request.elderGender() : Gender.FEMALE;
                String rawElderName = request.elderFullName() != null && !request.elderFullName().isBlank()
                        ? VietnameseNameValidator.normalizeAndValidate(request.elderFullName(),
                                "Họ và tên Người cao tuổi")
                        : "Người cao tuổi";
                String formattedElderName = ElderServiceImpl.formatElderHonorificName(rawElderName, elderGender);

                LocalDate dob;
                if (request.elderDateOfBirth() != null) {
                    dob = request.elderDateOfBirth();
                } else if (request.elderAge() != null) {
                    dob = LocalDate.now().minusYears(request.elderAge());
                } else {
                    dob = LocalDate.of(1950, 1, 1);
                }

                String primaryRel = nonBlankOrDefault(request.relationshipWithFamily(), "Người giám hộ");
                String emergencyPhone = request.localEmergencyPhone() != null && !request.localEmergencyPhone().isBlank()
                        ? request.localEmergencyPhone().trim()
                        : phone;
                Elder existingElder = hasText(request.elderFullName())
                        ? ElderServiceImpl.findExistingMatch(elders, rawElderName, dob).orElse(null)
                        : null;
                String cleanElderPhone = hasText(request.elderPhone())
                        ? validateStrictPhone(request.elderPhone().replaceAll("\\s+", "").trim())
                        : null;
                if (cleanElderPhone != null) {
                    elders.findByPhone(cleanElderPhone)
                            .filter(existing -> existingElder == null || !existing.getId().equals(existingElder.getId()))
                            .ifPresent(existing -> {
                                throw new ConflictException("Số điện thoại người cao tuổi đã được đăng ký cho hồ sơ khác");
                            });
                }
                Elder targetElder;
                boolean primaryMissing;
                if (existingElder != null) {
                    targetElder = existingElder;
                    ElderServiceImpl.mergeRegistrationDetailsIntoExistingElder(
                            targetElder,
                            request.elderHomeAddress(),
                            request.elderMedicalHistoryNotes(),
                            emergencyPhone);
                    if (!hasText(targetElder.getPhone()) && cleanElderPhone != null) {
                        targetElder.setPhone(cleanElderPhone);
                    }
                    primaryMissing = targetElder.getGuardians() == null
                            || targetElder.getGuardians().stream().noneMatch(link -> link.isPrimary());
                } else {
                    targetElder = new Elder();
                    targetElder.setFullName(formattedElderName);
                    targetElder.setDateOfBirth(dob);
                    targetElder.setGender(elderGender);
                    targetElder.setRelationshipWithFamily(primaryRel);
                    targetElder.setHomeAddress(nonBlankOrDefault(request.elderHomeAddress(), "Chưa cập nhật địa chỉ"));
                    if (hasText(request.elderMedicalHistoryNotes())) {
                        targetElder.setMedicalHistoryNotes(request.elderMedicalHistoryNotes().trim());
                    }
                    targetElder.setLocalEmergencyPhone(emergencyPhone);
                    if (cleanElderPhone != null) {
                        targetElder.setPhone(cleanElderPhone);
                    }
                    targetElder.setProfileStatus(ElderProfileStatus.ACTIVE);
                    primaryMissing = true;
                }
                targetElder.linkGuardian(savedFamily, primaryRel, primaryMissing);
                if (savedSecondary != null) {
                    String secondaryRel = nonBlankOrDefault(
                            request.secondaryGuardianRelationship(), "Người giám hộ");
                    targetElder.linkGuardian(savedSecondary, secondaryRel, false);
                }
                elders.save(targetElder);
                if (request.elderHomePoint() != null && hasText(request.elderHomeAddress())
                        && (existingElder == null || primaryMissing)
                        && targetElder.getHomeAddress().equals(request.elderHomeAddress().trim())) {
                    careLocations.save(CareLocationStore.HOME, targetElder.getId(),
                            targetElder.getHomeAddress(), request.elderHomePoint());
                }
            }

            CustomUserDetails principal = new CustomUserDetails(
                    savedFamily.getId(), savedFamily.getPhone(), UserRole.FAMILY_MEMBER,
                    true, false, null, savedFamily.getFullName());
            return issueAuthResponse(principal, PERSISTENT_SESSION_EXPIRATION_MS);
        }

        // UC-01 Người chăm sóc Step 1: Account registration only (Phone-Only)
        if (caregivers.existsByPhone(phone)) {
            throw new ConflictException();
        }
        Caregiver caregiver = new Caregiver();
        caregiver.setFullName(primaryFullName);
        caregiver.setPhone(phone);
        caregiver.setPasswordHash(passwordEncoder.encode(request.password()));
        if (request.personalBio() != null && !request.personalBio().isBlank()) {
            caregiver.setPersonalBio(request.personalBio().trim());
        }
        if (request.skills() != null) {
            caregiver.setSkills(objectMapper.valueToTree(request.skills()));
        }
        if (request.desiredJobs() != null) {
            caregiver.setDesiredJobs(objectMapper.valueToTree(request.desiredJobs()));
        }
        caregiver.setRecruitmentStatus(RecruitmentStatus.PENDING);
        caregiver.setAccountStatus(AccountStatus.ACTIVE);
        Caregiver saved = caregivers.save(caregiver);

        CustomUserDetails principal = new CustomUserDetails(
                saved.getId(), saved.getPhone(), UserRole.CAREGIVER, true, false, null, saved.getFullName());
        return issueAuthResponse(principal, PERSISTENT_SESSION_EXPIRATION_MS);
    }

    @Override
    @Transactional(readOnly = true)
    public CurrentAccountResponse me(CustomUserDetails actor) {
        if (actor == null) {
            throw new UnauthorizedException();
        }
        return switch (actor.role()) {
            case ADMIN -> {
                Admin a = admins.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
                yield new CurrentAccountResponse(a.getId(), UserRole.ADMIN,
                        a.getPhone(), a.getFullName(), a.getStatus().name(), null, null);
            }
            case MANAGER -> {
                Manager m = managers.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
                yield new CurrentAccountResponse(m.getId(), UserRole.MANAGER,
                        m.getPhone(), m.getFullName(), m.getAccountStatus().name(), null, null);
            }
            case STAFF -> {
                Staff s = staffs.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
                yield new CurrentAccountResponse(s.getId(), UserRole.STAFF,
                        s.getPhone(), s.getFullName(), s.getAccountStatus().name(), s.getWorkShift(), null);
            }
            case FAMILY_MEMBER -> {
                FamilyMember f = familyMembers.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
                yield new CurrentAccountResponse(f.getId(), UserRole.FAMILY_MEMBER,
                        f.getPhone(), f.getFullName(), f.getAccountStatus().name(), null, null);
            }
            case CAREGIVER -> {
                Caregiver c = caregivers.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
                yield new CurrentAccountResponse(c.getId(), UserRole.CAREGIVER,
                        c.getPhone(), c.getFullName(), c.getAccountStatus().name(), null, c.getRecruitmentStatus());
            }
            case ELDER -> {
                Elder e = elders.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
                yield new CurrentAccountResponse(e.getId(), UserRole.ELDER,
                        e.getPhone(), e.getFullName(),
                        e.getAccountStatus() == null ? AccountStatus.ACTIVE.name() : e.getAccountStatus().name(),
                        null, null);
            }
        };
    }

    @Override
    @Transactional(readOnly = true)
    public MyPermissionsResponse myPermissions(CustomUserDetails actor) {
        if (actor == null) {
            throw new UnauthorizedException();
        }
        return new MyPermissionsResponse(
                actor.role(),
                adminService.getEffectiveAllowedCodesForRole(actor.role()),
                adminService.getCatalogForRole(actor.role()));
    }

    @Override
    @Transactional
    public void logout(CustomUserDetails actor) {
        if (actor == null) {
            throw new UnauthorizedException();
        }
        revokeTokensBeforeNow(actor.id(), actor.role());
        if (actor.role() == UserRole.STAFF && staffAttendanceService != null) {
            try {
                staffAttendanceService.recordLogoutCheckOut(actor.id());
            } catch (Exception ex) {
                log.warn("Không ghi nhận được giờ check-out khi Staff {} đăng xuất: {}", actor.id(), ex.getMessage());
            }
        }
    }

    private void recordStaffLoginCheckIn(CustomUserDetails principal) {
        if (principal != null && principal.role() == UserRole.STAFF && staffAttendanceService != null) {
            try {
                staffAttendanceService.recordLoginCheckIn(principal.id());
            } catch (Exception ex) {
                log.warn("Không ghi nhận được giờ check-in khi Staff {} đăng nhập: {}", principal.id(), ex.getMessage());
            }
        }
    }

    private boolean isUserAccountRole(UserRole role) {
        return role == UserRole.FAMILY_MEMBER;
    }

    private boolean isCompatibleOtpRole(UserRole issuedFor, UserRole requested) {
        if (issuedFor == requested) {
            return true;
        }
        return isUserAccountRole(issuedFor) && isUserAccountRole(requested);
    }

    private CustomUserDetails authenticateForRole(
            UserRole role, ResolvedIdentifier resolved, String password, String attemptKey) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            recordFailedLogin(attemptKey);
            throw new UnauthorizedException();
        }
        var credentials = UsernamePasswordAuthenticationToken.unauthenticated(
                role.name() + ":" + resolved.method().name() + ":" + resolved.value(), password);
        try {
            var principal = (CustomUserDetails) authentication.authenticate(credentials).getPrincipal();
            failedLogins.remove(attemptKey);
            return principal;
        } catch (AuthenticationException ex) {
            recordFailedLogin(attemptKey);
            throw ex;
        }
    }

    private CustomUserDetails authenticateAcrossCandidates(
            ResolvedIdentifier resolved, String password, String channel) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new UnauthorizedException();
        }
        List<UserRole> candidates = resolveChannelRoles(channel);
        List<CustomUserDetails> matched = new ArrayList<>();
        boolean checkedPassword = false;

        for (UserRole role : candidates) {
            try {
                CustomUserDetails user = userDetailsService.loadUserByUsername(
                        role.name() + ":" + resolved.method().name() + ":" + resolved.value());
                checkedPassword = true;
                if (user.isEnabled() && user.isAccountNonLocked()
                        && hasText(user.getPassword())
                        && passwordEncoder.matches(password, user.getPassword())) {
                    user.eraseCredentials();
                    matched.add(user);
                }
            } catch (UsernameNotFoundException ignored) {
                // Continue checking remaining candidate role tables
            }
        }
        if (!checkedPassword) {
            passwordEncoder.matches(password, dummyHash());
        }
        if (matched.size() != 1) {
            throw new UnauthorizedException();
        }
        return matched.getFirst();
    }

    private ResolvedIdentifier resolveAndValidateIdentifier(String rawIdentifier, LoginMethod requestedMethod) {
        if (rawIdentifier == null || rawIdentifier.isBlank()) {
            throw new BadRequestException();
        }
        if (requestedMethod == LoginMethod.EMAIL) {
            throw new BadRequestException();
        }
        String trimmed = rawIdentifier.trim();
        if (PHONE_PATTERN.matcher(trimmed).matches()) {
            return new ResolvedIdentifier(LoginMethod.PHONE, trimmed);
        }
        throw new BadRequestException();
    }

    private String validateStrictPhone(String rawPhone) {
        if (rawPhone == null) {
            throw new BadRequestException();
        }
        String trimmed = rawPhone.trim();
        if (!PHONE_PATTERN.matcher(trimmed).matches()) {
            throw new BadRequestException();
        }
        return trimmed;
    }

    private String generateSixDigitOtp() {
        return String.format("%06d", OTP_RANDOM.nextInt(1_000_000));
    }

    private void logOtpToVsCodeTerminal(String flowTitle, String target, String roleLabel, String otpCode) {
        log.info("""

                ============================================================
                [CareNest OTP - {}]
                Tai khoan (SDT / Gmail) : {}
                Vai tro                 : {}
                MA OTP NGAU NHIEN (6 SO): {}
                Hieu luc                : {} giay (5 phut)
                ============================================================""",
                flowTitle, target, roleLabel, otpCode, OTP_TTL_SECONDS);
    }

    private String roleDisplayName(UserRole role) {
        return switch (role) {
            case ADMIN -> "ADMIN (Quan tri he thong)";
            case MANAGER -> "MANAGER (Quan ly dieu phoi)";
            case STAFF -> "STAFF (Nhan vien truc giam sat)";
            case FAMILY_MEMBER -> "User";
            case CAREGIVER -> "CAREGIVER (Nguoi cham soc)";
            case ELDER -> "ELDER (Nguoi cao tuoi)";
        };
    }

    private boolean shouldIssuePersistentToken(Boolean rememberMe, String channel) {
        if (Boolean.TRUE.equals(rememberMe)) {
            return true;
        }
        return channel != null && "MOBILE".equalsIgnoreCase(channel.trim());
    }

    private String normalizeScope(String channel) {
        return channel == null || channel.isBlank()
                ? "ALL"
                : channel.trim().toUpperCase(Locale.ROOT);
    }

    private String loginOtpKey(String scope, LoginMethod method, String identifier) {
        return scope + ":" + method.name() + ":" + identifier.toLowerCase(Locale.ROOT);
    }

    private String dummyHash() {
        String cached = dummyPasswordHash;
        if (cached == null) {
            cached = passwordEncoder.encode("carenest-timing-protection-dummy-secret");
            dummyPasswordHash = cached;
        }
        return cached;
    }

    private String attemptKey(String scope, String normalizedIdentifier) {
        return scope + ":" + normalizedIdentifier.trim().toLowerCase(Locale.ROOT);
    }

    private void assertNotRateLimited(String key) {
        FailedLoginAttempt attempt = failedLogins.get(key);
        if (attempt == null) {
            return;
        }
        if (Instant.now().isAfter(attempt.windowEndsAt())) {
            failedLogins.remove(key);
            return;
        }
        if (attempt.failures() >= MAX_FAILED_LOGIN_ATTEMPTS) {
            throw new TooManyRequestsException();
        }
    }

    private void recordFailedLogin(String key) {
        Instant now = Instant.now();
        failedLogins.compute(key, (k, existing) -> {
            if (existing == null || now.isAfter(existing.windowEndsAt())) {
                return new FailedLoginAttempt(1, now.plus(LOGIN_LOCKOUT_DURATION));
            }
            return new FailedLoginAttempt(existing.failures() + 1, existing.windowEndsAt());
        });
    }

    private void pruneExpiredState() {
        Instant now = Instant.now();
        otpStore.entrySet().removeIf(entry -> now.isAfter(entry.getValue().expiresAt()));
        forgotOtpStore.entrySet().removeIf(entry -> now.isAfter(entry.getValue().expiresAt()));
        loginOtpStore.entrySet().removeIf(entry -> now.isAfter(entry.getValue().expiresAt()));
        failedLogins.entrySet().removeIf(entry -> now.isAfter(entry.getValue().windowEndsAt()));
    }

    @Override
    public OtpSendResponse sendForgotPasswordOtp(ForgotPasswordOtpRequest request) {
        String phone = validateStrictPhone(request.phone());
        UserRole matchedRole = findExistingPhoneRole(phone);
        if (matchedRole == null) {
            throw new ResourceNotFoundException("Không tìm thấy tài khoản với số điện thoại " + phone);
        }
        pruneExpiredState();
        String otpCode = generateSixDigitOtp();
        forgotOtpStore.put(phone, new OtpRecord(
                otpCode,
                matchedRole,
                Instant.now().plusSeconds(OTP_TTL_SECONDS),
                false));
        logOtpToVsCodeTerminal(
                "Quen mat khau / Dat lai mat khau",
                phone,
                roleDisplayName(matchedRole),
                otpCode);
        return new OtpSendResponse(
                phone,
                OTP_TTL_SECONDS,
                "Mã OTP khôi phục mật khẩu 6 số đã được gửi về Terminal Visual Studio Code.");
    }

    @Override
    public boolean verifyForgotPasswordOtp(OtpVerifyRequest request) {
        String phone = validateStrictPhone(request.phone());
        String submitted = request.otpCode().trim();
        OtpRecord record = forgotOtpStore.get(phone);
        if (record == null || Instant.now().isAfter(record.expiresAt()) || !record.code().equals(submitted)) {
            throw new BadRequestException("Mã OTP không hợp lệ hoặc đã hết hạn");
        }
        forgotOtpStore.put(phone, new OtpRecord(record.code(), record.accountType(), record.expiresAt(), true));
        return true;
    }

    @Override
    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String phone = validateStrictPhone(request.phone());
        if (request.newPassword().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BadRequestException("Mật khẩu tối đa 72 ký tự");
        }
        OtpRecord record = forgotOtpStore.get(phone);
        if (record == null
                || Instant.now().isAfter(record.expiresAt())
                || !record.code().equals(request.otpCode().trim())) {
            throw new BadRequestException("Mã OTP không hợp lệ hoặc đã hết hạn");
        }
        forgotOtpStore.remove(phone);

        String encoded = passwordEncoder.encode(request.newPassword());
        if (familyMembers.findByPhone(phone).map(f -> {
            f.setPasswordHash(encoded);
            familyMembers.save(f);
            revokeTokensBeforeNow(f.getId(), UserRole.FAMILY_MEMBER);
            return true;
        }).orElse(false)) {
            return;
        }
        if (elders.findByPhone(phone).map(e -> {
            e.setPasswordHash(encoded);
            elders.save(e);
            revokeTokensBeforeNow(e.getId(), UserRole.ELDER);
            return true;
        }).orElse(false)) {
            return;
        }
        if (caregivers.findByPhone(phone).map(c -> {
            c.setPasswordHash(encoded);
            caregivers.save(c);
            revokeTokensBeforeNow(c.getId(), UserRole.CAREGIVER);
            return true;
        }).orElse(false)) {
            return;
        }
        if (staffs.findByPhone(phone).map(s -> {
            s.setPasswordHash(encoded);
            staffs.save(s);
            revokeTokensBeforeNow(s.getId(), UserRole.STAFF);
            return true;
        }).orElse(false)) {
            return;
        }
        if (managers.findByPhone(phone).map(m -> {
            m.setPasswordHash(encoded);
            managers.save(m);
            revokeTokensBeforeNow(m.getId(), UserRole.MANAGER);
            return true;
        }).orElse(false)) {
            return;
        }
        if (admins.findByPhone(phone).map(a -> {
            a.setPasswordHash(encoded);
            admins.save(a);
            revokeTokensBeforeNow(a.getId(), UserRole.ADMIN);
            return true;
        }).orElse(false)) {
            return;
        }
        throw new ResourceNotFoundException("Không tìm thấy tài khoản để đặt lại mật khẩu");
    }

    private void revokeTokensBeforeNow(String accountId, UserRole role) {
        if (tokenRevocations == null || accountId == null || role == null) {
            return;
        }
        LocalDateTime nowUtc = LocalDateTime.ofInstant(Instant.now(), ZoneOffset.UTC);
        tokenRevocations.save(new AuthTokenRevocation(accountId, role, nowUtc));
    }

    private UserRole findExistingPhoneRole(String phone) {
        if (familyMembers.existsByPhone(phone))
            return UserRole.FAMILY_MEMBER;
        if (elders.existsByPhone(phone))
            return UserRole.ELDER;
        if (caregivers.existsByPhone(phone))
            return UserRole.CAREGIVER;
        if (staffs.existsByPhone(phone))
            return UserRole.STAFF;
        if (managers.existsByPhone(phone))
            return UserRole.MANAGER;
        if (admins.existsByPhone(phone))
            return UserRole.ADMIN;
        return null;
    }

    private AuthResponse issueAuthResponse(CustomUserDetails principal, long expirationMs) {
        return new AuthResponse(
                tokens.issue(principal, expirationMs),
                "Bearer",
                expirationMs,
                principal.id(),
                principal.role(),
                principal.fullName(),
                principal.getUsername());
    }

    private List<UserRole> resolveChannelRoles(String channel) {
        if (channel == null || channel.isBlank()) {
            return List.of(UserRole.ADMIN, UserRole.MANAGER, UserRole.STAFF,
                    UserRole.FAMILY_MEMBER, UserRole.ELDER, UserRole.CAREGIVER);
        }
        return switch (channel.trim().toUpperCase(Locale.ROOT)) {
            case "WEB" -> List.of(UserRole.ADMIN, UserRole.MANAGER, UserRole.STAFF);
            case "MOBILE" -> List.of(UserRole.FAMILY_MEMBER, UserRole.ELDER, UserRole.CAREGIVER);
            default -> throw new BadRequestException();
        };
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private String nonBlankOrDefault(String value, String fallback) {
        return value != null && !value.isBlank() ? value.trim() : fallback;
    }
}
