package com.carenest.backend.service.impl;

import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.CaregiverAvailability;
import com.carenest.backend.entity.CatalogService;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.CaregiverAvailabilityRepository;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.CatalogServiceRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CaregiverWorkSettingsService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CaregiverWorkSettingsServiceImpl implements CaregiverWorkSettingsService {
    private static final ZoneId WORK_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final CaregiverRepository caregivers;
    private final CaregiverAvailabilityRepository slots;
    private final ObjectMapper mapper;
    private final CaregiverSchedule schedule;
    private final CatalogServiceRepository catalog;

    @Override
    @Transactional(readOnly = true)
    public List<Slot> availability(CustomUserDetails actor, LocalDate from, LocalDate to) {
        Caregiver caregiver = approved(actor, false);
        if (!to.isAfter(from) || from.getYear() < 1000 || to.getYear() > 9999
                || to.isAfter(from.plusDays(62))) {
            throw new BadRequestException("Khoảng xem lịch phải từ 1 đến 62 ngày.");
        }
        return slots.findByCaregiverIdAndStartsAtLessThanAndEndsAtGreaterThanOrderByStartsAt(
                caregiver.getId(), to.atStartOfDay(), from.atStartOfDay())
                .stream().map(this::response).toList();
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Slot save(CustomUserDetails actor, String slotId, SlotInput input) {
        // Lock the caregiver so all writes for this owner validate against the latest slots.
        Caregiver caregiver = approved(actor, true);
        CaregiverAvailability slot = slotId == null ? new CaregiverAvailability() : ownSlot(caregiver, slotId);
        LocalDateTime start = input.startsAt();
        LocalDateTime end = input.endsAt();
        if (start.isBefore(LocalDateTime.now(WORK_ZONE)) || !end.isAfter(start)
                || end.getYear() > 9999 || end.isAfter(start.toLocalDate().plusDays(1).atStartOfDay())
                || start.getSecond() != 0 || end.getSecond() != 0 || start.getNano() != 0 || end.getNano() != 0) {
            throw new BadRequestException("Chọn khung giờ trong tương lai, theo phút và trong cùng ngày.");
        }
        if (slots.existsByCaregiverIdAndStartsAtLessThanAndEndsAtGreaterThanAndIdNot(
                caregiver.getId(), end, start, slotId == null ? "" : slotId)) {
            throw new ConflictException("Khung giờ này trùng với lịch rảnh đã lưu.");
        }
        if (slotId != null) {
            CaregiverAvailability replacement = new CaregiverAvailability();
            replacement.setStartsAt(start);
            replacement.setEndsAt(end);
            schedule.requireCoverageAfterChange(slot, replacement);
        }
        slot.setCaregiverId(caregiver.getId());
        slot.setStartsAt(start);
        slot.setEndsAt(end);
        return response(slots.save(slot));
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void delete(CustomUserDetails actor, String slotId) {
        var slot = ownSlot(approved(actor, true), slotId);
        schedule.requireCoverageAfterChange(slot, null);
        slots.delete(slot);
    }

    @Override
    @Transactional(readOnly = true)
    public Jobs jobs(CustomUserDetails actor) {
        Caregiver caregiver = approved(actor, false);
        var services = catalog.findAllByOrderByNameAscCodeAsc();
        return jobResponse(services, storedCodes(caregiver, catalogCodes(services)));
    }

    @Override
    @Transactional
    public Jobs saveJobs(CustomUserDetails actor, JobsInput input) {
        Caregiver caregiver = approved(actor, true);
        var services = catalog.findAllByOrderByNameAscCodeAsc();
        var activeCodes = new LinkedHashSet<String>();
        for (var service : services) {
            if (service.isActive()) {
                activeCodes.add(service.getCode());
            }
        }
        var codes = catalogCodes(services);
        var selected = storedCodes(caregiver, codes);
        var requested = new LinkedHashSet<String>();
        for (String code : input.desiredJobs()) {
            String resolved = codes.get(code);
            if (resolved == null || (!activeCodes.contains(resolved) && !selected.contains(resolved))) {
                throw new BadRequestException("Dịch vụ không còn khả dụng. Vui lòng tải lại danh mục.");
            }
            requested.add(resolved);
        }

        // Only replace visible choices. Keep selections for services that may be reactivated.
        selected.removeAll(activeCodes);
        selected.addAll(requested);
        // Preserve legacy keys for callers that still render those labels.
        var storageCodes = new HashMap<String, String>();
        for (var service : services) {
            if (service.getPreferredJob() != null) {
                String legacy = service.getPreferredJob().name();
                if (service.getCode().equals(codes.get(legacy))) {
                    storageCodes.put(service.getCode(), legacy);
                }
            }
        }
        caregiver.setDesiredJobs(mapper.valueToTree(selected.stream()
                .map(code -> storageCodes.getOrDefault(code, code))
                .toList()));
        return jobResponse(services, selected);
    }

    private Set<String> storedCodes(Caregiver caregiver, Map<String, String> catalogCodes) {
        var codes = new LinkedHashSet<String>();
        JsonNode saved = caregiver.getDesiredJobs();
        if (saved != null && saved.isArray()) {
            for (JsonNode entry : saved) {
                if (entry.isTextual()) {
                    String key = entry.asText();
                    codes.add(catalogCodes.getOrDefault(key, key));
                }
            }
        }
        return codes;
    }

    private Map<String, String> catalogCodes(List<CatalogService> services) {
        var codes = new HashMap<String, String>();
        for (var service : services) {
            codes.put(service.getCode(), service.getCode());
        }
        for (var service : services) {
            if (service.getPreferredJob() != null) {
                codes.putIfAbsent(service.getPreferredJob().name(), service.getCode());
            }
        }
        return codes;
    }

    private Jobs jobResponse(List<CatalogService> services, Set<String> selected) {
        List<PreferredService> active = services.stream()
                .filter(CatalogService::isActive)
                .map(service -> new PreferredService(service.getCode(), service.getName(), service.getServiceGroup()))
                .toList();
        return new Jobs(active.stream().map(PreferredService::code).filter(selected::contains).toList(), active);
    }

    private Caregiver approved(CustomUserDetails actor, boolean lock) {
        if (actor == null || actor.role() != UserRole.CAREGIVER) {
            throw new ForbiddenException();
        }
        Caregiver caregiver = (lock ? caregivers.findForUpdate(actor.id()) : caregivers.findById(actor.id()))
                .orElseThrow(ForbiddenException::new);
        if (caregiver.getAccountStatus() != AccountStatus.ACTIVE
                || caregiver.getRecruitmentStatus() != RecruitmentStatus.APPROVED) {
            throw new ForbiddenException();
        }
        return caregiver;
    }

    private CaregiverAvailability ownSlot(Caregiver caregiver, String slotId) {
        return slots.findByIdAndCaregiverId(slotId, caregiver.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy khung giờ."));
    }

    private Slot response(CaregiverAvailability slot) {
        return new Slot(slot.getId(), slot.getStartsAt(), slot.getEndsAt());
    }
}
