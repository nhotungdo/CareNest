package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.FamilyMemberResponse;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.FamilyMemberRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.FamilyMemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FamilyMemberServiceImpl implements FamilyMemberService {
    private final FamilyMemberRepository repository;

    @Override
    public FamilyMemberResponse get(CustomUserDetails actor, String id) {
        if (actor.role() != UserRole.FAMILY_MEMBER || !actor.id().equals(id)) {
            throw new ForbiddenException();
        }
        return repository.findById(id).map(this::toResponse).orElseThrow(ResourceNotFoundException::new);
    }

    private FamilyMemberResponse toResponse(FamilyMember entity) {
        return new FamilyMemberResponse(
                entity.getId(),
                entity.getPhone(),
                entity.getEmail(),
                entity.getFullName(),
                entity.getAccountStatus(),
                entity.getCreatedAt());
    }
}
