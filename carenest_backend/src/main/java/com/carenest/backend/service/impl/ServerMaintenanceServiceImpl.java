package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.CreateServerMaintenanceRequest;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.ServerMaintenanceResponse;
import com.carenest.backend.entity.ServerMaintenance;
import com.carenest.backend.enums.MaintenanceStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.NotImplementedException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.AdminRepository;
import com.carenest.backend.repository.ServerMaintenanceRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ServerMaintenanceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ServerMaintenanceServiceImpl implements ServerMaintenanceService {
    private final ServerMaintenanceRepository repository;
    private final AdminRepository adminRepository;

    @Override
    public ServerMaintenanceResponse get(CustomUserDetails actor, String id) {
        throw new NotImplementedException();
    }

    @Override
    public PageResponse<ServerMaintenanceResponse> list(CustomUserDetails actor, int page, int size) {
        if (actor.role() != UserRole.ADMIN) {
            throw new ForbiddenException();
        }
        return PageResponse.from(
                repository.findAllByOrderByPerformedAtDesc(ApiPage.of(page, size)).map(this::toResponse));
    }

    @Override
    @Transactional
    public ServerMaintenanceResponse create(
            CustomUserDetails actor, CreateServerMaintenanceRequest request) {
        if (actor.role() != UserRole.ADMIN) {
            throw new ForbiddenException();
        }
        var admin = adminRepository.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
        var entity = new ServerMaintenance();
        entity.setAdmin(admin);
        entity.setServerModule(request.serverModule());
        entity.setActionTitle(request.actionTitle().trim());
        entity.setStatus(request.status() != null ? request.status() : MaintenanceStatus.COMPLETED);
        entity.setTechnicalLog(request.technicalLog() != null ? request.technicalLog().trim() : null);
        return toResponse(repository.save(entity));
    }

    private ServerMaintenanceResponse toResponse(ServerMaintenance entity) {
        return new ServerMaintenanceResponse(
                entity.getId(),
                entity.getServerModule(),
                entity.getActionTitle(),
                entity.getStatus(),
                entity.getPerformedAt(),
                entity.getTechnicalLog());
    }
}
