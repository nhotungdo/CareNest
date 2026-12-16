package com.carenest.backend.security;

import com.carenest.backend.entity.Admin;
import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Manager;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.AdminStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.repository.AdminRepository;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.FamilyMemberRepository;
import com.carenest.backend.repository.ManagerRepository;
import com.carenest.backend.repository.StaffRepository;
import java.util.Optional;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {
    private static final Pattern PHONE_PATTERN = Pattern.compile("^0\\d{9}$");

    private final AdminRepository admins;
    private final StaffRepository staffs;
    private final ManagerRepository managers;
    private final FamilyMemberRepository familyMembers;
    private final ElderRepository elders;
    private final CaregiverRepository caregivers;

    /** Tải thông tin tài khoản theo vai trò và số điện thoại (Phone-Only). */
    @Override
    public CustomUserDetails loadUserByUsername(String accountAndIdentifier) {
        int firstSep = accountAndIdentifier.indexOf(':');
        if (firstSep < 1) {
            throw new UsernameNotFoundException("Invalid credentials");
        }
        UserRole role;
        try {
            role = UserRole.valueOf(accountAndIdentifier.substring(0, firstSep));
        } catch (IllegalArgumentException ex) {
            throw new UsernameNotFoundException("Invalid credentials");
        }

        String remainder = accountAndIdentifier.substring(firstSep + 1);
        String phone;
        int secondSep = remainder.indexOf(':');
        if (secondSep > 0 && "PHONE".equals(remainder.substring(0, secondSep))) {
            phone = remainder.substring(secondSep + 1).trim();
        } else if (secondSep > 0 && "EMAIL".equals(remainder.substring(0, secondSep))) {
            throw new UsernameNotFoundException("Email login is disabled; use phone number");
        } else {
            phone = remainder.trim();
        }

        if (!PHONE_PATTERN.matcher(phone).matches()) {
            throw new UsernameNotFoundException("Invalid phone format");
        }

        return loadByPhoneOnly(role, phone)
                .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
    }

    public Optional<CustomUserDetails> findActiveUser(String id, UserRole role) {
        return switch (role) {
            case ADMIN -> admins.findByIdAndStatus(id, AdminStatus.ACTIVE)
                    .map(this::principal);
            case STAFF -> staffs.findByIdAndAccountStatus(id, AccountStatus.ACTIVE)
                    .map(this::principal);
            case MANAGER -> managers.findByIdAndAccountStatus(id, AccountStatus.ACTIVE)
                    .map(this::principal);
            case FAMILY_MEMBER -> familyMembers.findByIdAndAccountStatus(id, AccountStatus.ACTIVE)
                    .map(this::principal);
            case ELDER -> elders.findByIdAndAccountStatus(id, AccountStatus.ACTIVE)
                    .map(this::principal);
            case CAREGIVER -> caregivers.findByIdAndAccountStatus(id, AccountStatus.ACTIVE)
                    .map(this::principal);
        };
    }

    private Optional<CustomUserDetails> loadByPhoneOnly(UserRole role, String phone) {
        return switch (role) {
            case ADMIN -> admins.findByPhone(phone).map(this::principal);
            case STAFF -> staffs.findByPhone(phone).map(this::principal);
            case MANAGER -> managers.findByPhone(phone).map(this::principal);
            case FAMILY_MEMBER -> familyMembers.findByPhone(phone).map(this::principal);
            case ELDER -> elders.findByPhone(phone).map(this::principal);
            case CAREGIVER -> caregivers.findByPhone(phone).map(this::principal);
        };
    }

    private CustomUserDetails principal(Admin account) {
        return new CustomUserDetails(account.getId(), account.getPhone(), UserRole.ADMIN,
                account.getStatus() == AdminStatus.ACTIVE,
                false, account.getPasswordHash(), account.getFullName());
    }

    private CustomUserDetails principal(Staff account) {
        return new CustomUserDetails(account.getId(), account.getPhone(), UserRole.STAFF,
                account.getAccountStatus() == AccountStatus.ACTIVE,
                account.getAccountStatus() == AccountStatus.LOCKED, account.getPasswordHash(), account.getFullName());
    }

    private CustomUserDetails principal(Manager account) {
        return new CustomUserDetails(account.getId(), account.getPhone(), UserRole.MANAGER,
                account.getAccountStatus() == AccountStatus.ACTIVE,
                account.getAccountStatus() == AccountStatus.LOCKED, account.getPasswordHash(), account.getFullName());
    }

    private CustomUserDetails principal(FamilyMember account) {
        return new CustomUserDetails(account.getId(), account.getPhone(), UserRole.FAMILY_MEMBER,
                account.getAccountStatus() == AccountStatus.ACTIVE,
                account.getAccountStatus() == AccountStatus.LOCKED, account.getPasswordHash(), account.getFullName());
    }

    private CustomUserDetails principal(Elder account) {
        String identifier = (account.getPhone() != null && !account.getPhone().isBlank())
                ? account.getPhone()
                : ((account.getLocalEmergencyPhone() != null && !account.getLocalEmergencyPhone().isBlank())
                        ? account.getLocalEmergencyPhone()
                        : account.getId());
        return new CustomUserDetails(account.getId(), identifier, UserRole.ELDER,
                account.getAccountStatus() == AccountStatus.ACTIVE,
                account.getAccountStatus() == AccountStatus.LOCKED, account.getPasswordHash(), account.getFullName());
    }

    private CustomUserDetails principal(Caregiver account) {
        return new CustomUserDetails(account.getId(), account.getPhone(), UserRole.CAREGIVER,
                account.getAccountStatus() == AccountStatus.ACTIVE,
                account.getAccountStatus() == AccountStatus.LOCKED, account.getPasswordHash(), account.getFullName());
    }
}
