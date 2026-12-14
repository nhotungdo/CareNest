package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.ReminderRequest;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.ReminderResponse;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Reminder;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.ReminderRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.ReminderService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReminderServiceImpl implements ReminderService {
    private final ReminderRepository reminders;
    private final ElderRepository elders;
    private final SmartwatchRepository smartwatches;
    private final UserDataAccess access;

    @Override
    public PageResponse<ReminderResponse> list(CustomUserDetails actor, String elderId, int page, int size) {
        access.requireElderAccess(actor, elderId);
        Page<Reminder> result = reminders.findByElder_IdOrderByRemindTimeAsc(elderId, ApiPage.of(page, size));
        return PageResponse.from(result.map(ReminderServiceImpl::toResponse));
    }

    @Override
    public ReminderResponse get(CustomUserDetails actor, String id) {
        Reminder reminder = reminders.findById(id).orElseThrow(ResourceNotFoundException::new);
        access.requireElderAccess(actor, reminder.getElder().getId());
        return toResponse(reminder);
    }

    @Override
    @Transactional
    public ReminderResponse create(CustomUserDetails actor, ReminderRequest request) {
        requireWriteRole(actor);
        access.requireElderAccess(actor, request.elderId());

        Elder elder = elders.findById(request.elderId()).orElseThrow(ResourceNotFoundException::new);
        FamilyMember family = elder.getGuardians().stream()
                .map(g -> g.getFamilyMember())
                .filter(fm -> actor.role() == UserRole.FAMILY_MEMBER && fm != null && actor.id().equals(fm.getId()))
                .findFirst()
                .orElseGet(elder::primaryGuardian);
        if (family == null) {
            throw new BadRequestException("Hồ sơ Người cao tuổi chưa liên kết Người giám hộ");
        }
        Smartwatch smartwatch = resolveOwnedSmartwatch(elder.getId(), request.smartwatchId());

        String title = request.reminderTitle().trim();
        String prompt = request.voicePromptText().trim();
        String time = request.remindTime().trim();
        boolean isDailyFixed = request.isDailyFixed() == null || request.isDailyFixed();
        boolean isActive = request.isActive() == null || request.isActive();

        if (isActive && reminders.existsByElder_IdAndRemindTimeAndReminderTitleIgnoreCaseAndIsActiveTrue(
                elder.getId(), time, title)) {
            throw new ConflictException("Lịch nhắc trùng giờ và tiêu đề đã tồn tại");
        }

        Reminder entity = new Reminder();
        entity.setElder(elder);
        entity.setSmartwatch(smartwatch);
        entity.setFamilyMember(family);
        entity.setReminderTitle(title);
        entity.setVoicePromptText(prompt);
        entity.setRemindTime(time);
        entity.setIsDailyFixed(isDailyFixed);
        entity.setIsActive(isActive);
        return toResponse(reminders.save(entity));
    }

    @Override
    @Transactional
    public ReminderResponse update(CustomUserDetails actor, String id, ReminderRequest request) {
        requireWriteRole(actor);
        Reminder entity = reminders.findById(id).orElseThrow(ResourceNotFoundException::new);
        String elderId = entity.getElder().getId();
        if (!elderId.equals(request.elderId())) {
            throw new BadRequestException("Cannot change elderId of an existing reminder");
        }
        access.requireElderAccess(actor, elderId);

        Smartwatch smartwatch = resolveOwnedSmartwatch(elderId, request.smartwatchId());
        String title = request.reminderTitle().trim();
        String prompt = request.voicePromptText().trim();
        String time = request.remindTime().trim();
        boolean isDailyFixed = request.isDailyFixed() != null ? request.isDailyFixed() : Boolean.TRUE.equals(entity.getIsDailyFixed());
        boolean isActive = request.isActive() != null ? request.isActive() : Boolean.TRUE.equals(entity.getIsActive());

        if (isActive && reminders.existsByElder_IdAndRemindTimeAndReminderTitleIgnoreCaseAndIsActiveTrueAndIdNot(
                elderId, time, title, entity.getId())) {
            throw new ConflictException("Lịch nhắc trùng giờ và tiêu đề đã tồn tại");
        }

        entity.setSmartwatch(smartwatch);
        entity.setReminderTitle(title);
        entity.setVoicePromptText(prompt);
        entity.setRemindTime(time);
        entity.setIsDailyFixed(isDailyFixed);
        entity.setIsActive(isActive);
        return toResponse(reminders.save(entity));
    }

    @Override
    @Transactional
    public ReminderResponse toggle(CustomUserDetails actor, String id, boolean active) {
        requireWriteRole(actor);
        Reminder entity = reminders.findById(id).orElseThrow(ResourceNotFoundException::new);
        access.requireElderAccess(actor, entity.getElder().getId());

        if (active && reminders.existsByElder_IdAndRemindTimeAndReminderTitleIgnoreCaseAndIsActiveTrueAndIdNot(
                entity.getElder().getId(), entity.getRemindTime(), entity.getReminderTitle(), entity.getId())) {
            throw new ConflictException("Đã có lịch nhắc cùng giờ và tiêu đề đang bật");
        }
        entity.setIsActive(active);
        return toResponse(reminders.save(entity));
    }

    @Override
    @Transactional
    public void delete(CustomUserDetails actor, String id) {
        requireWriteRole(actor);
        Reminder entity = reminders.findById(id).orElseThrow(ResourceNotFoundException::new);
        access.requireElderAccess(actor, entity.getElder().getId());
        reminders.delete(entity);
    }

    private void requireWriteRole(CustomUserDetails actor) {
        if (actor.role() != UserRole.FAMILY_MEMBER && actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }
    }

    private Smartwatch resolveOwnedSmartwatch(String elderId, String smartwatchId) {
        if (smartwatchId != null && !smartwatchId.isBlank()) {
            Smartwatch watch = smartwatches.findById(smartwatchId)
                    .orElseThrow(ResourceNotFoundException::new);
            if (!watch.getElder().getId().equals(elderId)) {
                throw new ForbiddenException();
            }
            return watch;
        }
        return smartwatches.findByElder_Id(elderId)
                .orElseThrow(() -> new BadRequestException("Elder does not have a paired smartwatch"));
    }

    public static ReminderResponse toResponse(Reminder entity) {
        return new ReminderResponse(
                entity.getId(),
                entity.getElder().getId(),
                entity.getSmartwatch().getId(),
                entity.getReminderTitle(),
                entity.getVoicePromptText(),
                entity.getRemindTime(),
                entity.getIsDailyFixed(),
                entity.getIsActive(),
                entity.getLastRemindedAt());
    }
}
