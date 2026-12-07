package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.CareServiceResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.CareService;
import com.carenest.backend.repository.CareServiceRepository;
import com.carenest.backend.service.CareServiceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CareServiceServiceImpl implements CareServiceService {
    private final CareServiceRepository repository;

    @Override
    public PageResponse<CareServiceResponse> list(int page, int size) {
        return PageResponse.from(repository.findByIsActiveTrue(ApiPage.of(page, size))
                .map(this::toResponse));
    }

    private CareServiceResponse toResponse(CareService entity) {
        return new CareServiceResponse(
                entity.getId(),
                entity.getName(),
                entity.getSlug(),
                entity.getDescription(),
                entity.getPrice(),
                entity.getDurationMinutes(),
                entity.getIconName());
    }
}
