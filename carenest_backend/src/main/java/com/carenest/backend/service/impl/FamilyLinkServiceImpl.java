package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.CreateFamilyLinkRequest;
import com.carenest.backend.dto.response.FamilyLinkResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.FamilyLink;
import com.carenest.backend.exception.NotImplementedException;
import com.carenest.backend.repository.FamilyLinkRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.FamilyLinkService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FamilyLinkServiceImpl implements FamilyLinkService {
    private final FamilyLinkRepository repository;

    @Override
    public PageResponse<FamilyLinkResponse> list(CustomUserDetails actor, int page, int size) {
        return PageResponse.from(repository.findByElderlyUser_IdOrRelativeUser_Id(
                actor.id(), actor.id(), ApiPage.of(page, size)).map(this::toResponse));
    }

    @Override
    public FamilyLinkResponse create(CustomUserDetails actor, CreateFamilyLinkRequest request) {
        throw new NotImplementedException();
    }

    @Override
    public void revoke(CustomUserDetails actor, Long id) {
        throw new NotImplementedException();
    }

    private FamilyLinkResponse toResponse(FamilyLink entity) {
        return new FamilyLinkResponse(
                entity.getId(),
                entity.getElderlyUser().getId(),
                entity.getRelativeUser().getId(),
                entity.getRelationship(),
                entity.getIsPrimaryContact(),
                entity.getStatus(),
                entity.getCreatedAt());
    }
}
