package com.carenest.backend.security;

import com.carenest.backend.entity.Admin;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.entity.Manager;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.AdminStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.repository.AdminRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.repository.ManagerRepository;
import com.carenest.backend.repository.FamilyMemberRepository;
import com.carenest.backend.repository.CaregiverRepository;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {
    private final AdminRepository admins;
    private final StaffRepository staffs;
    private final ManagerRepository managers;
    private final FamilyMemberRepository familyMembers;
    private final CaregiverRepository caregivers;

    @Override
    public CustomUserDetails loadUserByUsername(String accountAndIdentifier) {
        int separator = accountAndIdentifier.indexOf(':');
        if (separator < 1) {
            throw new UsernameNotFoundException("Invalid credentials");
        }
        UserRole role;
        try {
            role = UserRole.valueOf(accountAndIdentifier.substring(0, separator));
        } catch (IllegalArgumentException ex) {
            throw new UsernameNotFoundException("Invalid credentials");
        }
        String identifier = accountAndIdentifier.substring(separator + 1);
        Optional<CustomUserDetails> account = switch (role) {
            case ADMIN -> singleMatch(admins.findByUsernameOrEmail(identifier, identifier))
                    .map(this::principal);
            case STAFF -> staffs.findByEmail(identifier)
                    .map(this::principal);
            case MANAGER -> managers.findByEmail(identifier)
                    .map(this::principal);
            case FAMILY_MEMBER -> singleMatch(familyMembers.findByPhoneOrEmail(identifier, identifier))
                    .map(this::principal);
            case CAREGIVER -> singleMatch(caregivers.findByPhoneOrEmail(identifier, identifier))
                    .map(this::principal);
        };
        return account.orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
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
            case CAREGIVER -> caregivers.findByIdAndAccountStatus(id, AccountStatus.ACTIVE)
                    .map(this::principal);
        };
    }

    private <T> Optional<T> singleMatch(List<T> matches) {
        return matches.size() == 1 ? Optional.of(matches.getFirst()) : Optional.empty();
    }

    private CustomUserDetails principal(Admin account) {
        return new CustomUserDetails(account.getId(), account.getUsername(), UserRole.ADMIN,
                account.getStatus() == AdminStatus.ACTIVE,
                false, account.getPasswordHash());
    }

    private CustomUserDetails principal(Staff account) {
        return new CustomUserDetails(account.getId(), account.getEmail(), UserRole.STAFF,
                account.getAccountStatus() == AccountStatus.ACTIVE,
                account.getAccountStatus() == AccountStatus.LOCKED, account.getPasswordHash());
    }

    private CustomUserDetails principal(Manager account) {
        return new CustomUserDetails(account.getId(), account.getEmail(), UserRole.MANAGER,
                account.getAccountStatus() == AccountStatus.ACTIVE,
                account.getAccountStatus() == AccountStatus.LOCKED, account.getPasswordHash());
    }

    private CustomUserDetails principal(FamilyMember account) {
        return new CustomUserDetails(account.getId(), account.getPhone(), UserRole.FAMILY_MEMBER,
                account.getAccountStatus() == AccountStatus.ACTIVE,
                account.getAccountStatus() == AccountStatus.LOCKED, account.getPasswordHash());
    }

    private CustomUserDetails principal(Caregiver account) {
        return new CustomUserDetails(account.getId(), account.getPhone(), UserRole.CAREGIVER,
                account.getAccountStatus() == AccountStatus.ACTIVE,
                account.getAccountStatus() == AccountStatus.LOCKED, account.getPasswordHash());
    }
}
