package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.AccountSummaryResponse;
import com.carenest.backend.dto.response.AdminResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.Admin;
import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Manager;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.AdminRepository;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.FamilyMemberRepository;
import com.carenest.backend.repository.ManagerRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.AdminService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminServiceImpl implements AdminService {
    private final AdminRepository repository;
    private final StaffRepository staffRepository;
    private final ManagerRepository managerRepository;
    private final FamilyMemberRepository familyMemberRepository;
    private final CaregiverRepository caregiverRepository;

    @Override
    public AdminResponse get(CustomUserDetails actor, String id) {
        if (actor.role() != UserRole.ADMIN || !actor.id().equals(id)) {
            throw new ForbiddenException();
        }
        return repository.findById(id).map(this::toResponse).orElseThrow(ResourceNotFoundException::new);
    }

    @Override
    public PageResponse<AccountSummaryResponse> listAccounts(
            CustomUserDetails actor, UserRole accountType, int page, int size) {
        if (actor.role() != UserRole.ADMIN) {
            throw new ForbiddenException();
        }
        var pageRequest = ApiPage.of(page, size);
        if (accountType != null) {
            return switch (accountType) {
                case ADMIN -> PageResponse.from(repository.findAll(pageRequest).map(this::toSummary));
                case STAFF -> PageResponse.from(staffRepository.findAll(pageRequest).map(this::toSummary));
                case MANAGER -> PageResponse.from(managerRepository.findAll(pageRequest).map(this::toSummary));
                case FAMILY_MEMBER -> PageResponse.from(
                        familyMemberRepository.findAll(pageRequest).map(this::toSummary));
                case CAREGIVER -> PageResponse.from(
                        caregiverRepository.findAll(pageRequest).map(this::toSummary));
            };
        }
        var all = new ArrayList<AccountSummaryResponse>();
        safeList(repository.findAll()).forEach(item -> all.add(toSummary(item)));
        safeList(managerRepository.findAll()).forEach(item -> all.add(toSummary(item)));
        safeList(staffRepository.findAll()).forEach(item -> all.add(toSummary(item)));
        safeList(caregiverRepository.findAll()).forEach(item -> all.add(toSummary(item)));
        safeList(familyMemberRepository.findAll()).forEach(item -> all.add(toSummary(item)));
        all.sort(Comparator.comparing(
                        AccountSummaryResponse::createdAt,
                        Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(AccountSummaryResponse::id, Comparator.nullsLast(Comparator.reverseOrder())));
        int total = all.size();
        int from = Math.min(page * size, total);
        int to = Math.min(from + size, total);
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / size);
        return new PageResponse<>(all.subList(from, to), page, size, total, totalPages);
    }

    @Override
    @Transactional
    public AccountSummaryResponse updateAccountStatus(
            CustomUserDetails actor, UserRole accountType, String id, AccountStatus status) {
        if (actor.role() != UserRole.ADMIN) {
            throw new ForbiddenException();
        }
        if (accountType == UserRole.ADMIN) {
            throw new BadRequestException();
        }
        return switch (accountType) {
            case STAFF -> {
                var staff = staffRepository.findById(id).orElseThrow(ResourceNotFoundException::new);
                staff.setAccountStatus(status);
                yield toSummary(staffRepository.save(staff));
            }
            case MANAGER -> {
                var manager = managerRepository.findById(id).orElseThrow(ResourceNotFoundException::new);
                manager.setAccountStatus(status);
                yield toSummary(managerRepository.save(manager));
            }
            case FAMILY_MEMBER -> {
                var family = familyMemberRepository.findById(id).orElseThrow(ResourceNotFoundException::new);
                family.setAccountStatus(status);
                yield toSummary(familyMemberRepository.save(family));
            }
            case CAREGIVER -> {
                var caregiver = caregiverRepository.findById(id).orElseThrow(ResourceNotFoundException::new);
                caregiver.setAccountStatus(status);
                yield toSummary(caregiverRepository.save(caregiver));
            }
            case ADMIN -> throw new BadRequestException();
        };
    }

    private <T> List<T> safeList(List<T> list) {
        return list == null ? List.of() : list;
    }

    private AccountSummaryResponse toSummary(Admin entity) {
        return new AccountSummaryResponse(
                entity.getId(),
                UserRole.ADMIN,
                entity.getPhone() != null ? entity.getPhone() : entity.getUsername(),
                entity.getPhone(),
                entity.getFullName(),
                entity.getStatus().name(),
                entity.getCreatedAt());
    }

    private AccountSummaryResponse toSummary(Staff entity) {
        return new AccountSummaryResponse(
                entity.getId(),
                UserRole.STAFF,
                entity.getPhone(),
                entity.getPhone(),
                entity.getFullName(),
                entity.getAccountStatus().name(),
                entity.getCreatedAt());
    }

    private AccountSummaryResponse toSummary(Manager entity) {
        return new AccountSummaryResponse(
                entity.getId(),
                UserRole.MANAGER,
                entity.getPhone(),
                entity.getPhone(),
                entity.getFullName(),
                entity.getAccountStatus().name(),
                entity.getCreatedAt());
    }

    private AccountSummaryResponse toSummary(FamilyMember entity) {
        return new AccountSummaryResponse(
                entity.getId(),
                UserRole.FAMILY_MEMBER,
                entity.getPhone(),
                entity.getPhone(),
                entity.getFullName(),
                entity.getAccountStatus().name(),
                entity.getCreatedAt());
    }

    private AccountSummaryResponse toSummary(Caregiver entity) {
        return new AccountSummaryResponse(
                entity.getId(),
                UserRole.CAREGIVER,
                entity.getPhone(),
                entity.getPhone(),
                entity.getFullName(),
                entity.getAccountStatus().name(),
                entity.getCreatedAt());
    }

    private AdminResponse toResponse(Admin entity) {
        return new AdminResponse(
                entity.getId(),
                entity.getUsername(),
                entity.getFullName(),
                entity.getPhone(),
                entity.getStatus(),
                entity.getCreatedAt());
    }
}
