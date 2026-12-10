package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.DueReminderResponse;
import com.carenest.backend.dto.response.ReminderResponse;
import com.carenest.backend.entity.AiCompanionSetting;
import com.carenest.backend.entity.AiVoiceProfile;
import com.carenest.backend.entity.Reminder;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.integration.googlecloud.GoogleCloudSpeechClient;
import com.carenest.backend.repository.AiCompanionSettingRepository;
import com.carenest.backend.repository.AiVoiceProfileRepository;
import com.carenest.backend.repository.ReminderRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * UC-26: Scheduler & delivery service for voice reminders on Smartwatch.
 * Evaluates active reminders on Asia/Ho_Chi_Minh time, prevents duplicate delivery on the same day
 * via lastRemindedAt, and supports manual trigger-now for live demo.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WatchReminderDeliveryService {
    public static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final long DUE_WINDOW_MINUTES = 2L;

    private final ReminderRepository reminders;
    private final AiCompanionSettingRepository companionSettings;
    private final AiVoiceProfileRepository voiceProfiles;
    private final GoogleCloudSpeechClient speechClient;
    private final UserDataAccess access;

    private final Set<String> manualTriggeredIds = ConcurrentHashMap.newKeySet();

    @Scheduled(fixedDelay = 30_000L)
    public void scanDueReminders() {
        LocalDateTime now = LocalDateTime.now(VN_ZONE);
        List<Reminder> active = reminders.findByIsActiveTrue();
        int dueCount = 0;
        for (Reminder reminder : active) {
            if (isDueNow(reminder, now)) {
                dueCount++;
            }
        }
        if (dueCount > 0) {
            log.info("UC-26 scheduler detected {} due reminder(s) at {}", dueCount, now.toLocalTime());
        }
    }

    @Transactional(readOnly = true)
    public List<ReminderResponse> listActiveForWatch(CustomUserDetails actor, String elderId) {
        access.requireElderAccess(actor, elderId);
        return reminders.findByElder_IdAndIsActiveTrueOrderByRemindTimeAsc(elderId).stream()
                .map(ReminderServiceImpl::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DueReminderResponse> getDueReminders(CustomUserDetails actor, String elderId) {
        return getDueRemindersAt(actor, elderId, LocalDateTime.now(VN_ZONE));
    }

    @Transactional(readOnly = true)
    public List<DueReminderResponse> getDueRemindersAt(
            CustomUserDetails actor, String elderId, LocalDateTime referenceNow) {
        access.requireElderAccess(actor, elderId);

        List<Reminder> elderReminders = reminders.findByElder_IdOrderByRemindTimeAsc(
                elderId, ApiPage.of(0, 100)).getContent();

        String voiceId = resolveVoiceProviderId(elderId);
        double speechRate = resolveSpeechRate(elderId);

        List<DueReminderResponse> due = new ArrayList<>();
        for (Reminder reminder : elderReminders) {
            boolean manual = manualTriggeredIds.contains(reminder.getId());
            boolean scheduledDue = Boolean.TRUE.equals(reminder.getIsActive()) && isDueNow(reminder, referenceNow);
            if (!manual && !scheduledDue) {
                continue;
            }
            String audioBase64 = speechClient.textToSpeechBase64(
                    reminder.getVoicePromptText(), voiceId, speechRate);
            due.add(new DueReminderResponse(
                    reminder.getId(),
                    reminder.getElder().getId(),
                    reminder.getReminderTitle(),
                    reminder.getVoicePromptText(),
                    reminder.getRemindTime(),
                    reminder.getIsDailyFixed(),
                    audioBase64,
                    manual));
        }
        return due;
    }

    @Transactional
    public ReminderResponse acknowledgeDelivered(CustomUserDetails actor, String reminderId) {
        Reminder reminder = reminders.findById(reminderId).orElseThrow(ResourceNotFoundException::new);
        access.requireElderAccess(actor, reminder.getElder().getId());
        manualTriggeredIds.remove(reminderId);

        reminder.setLastRemindedAt(LocalDateTime.now(VN_ZONE));
        if (!Boolean.TRUE.equals(reminder.getIsDailyFixed())) {
            reminder.setIsActive(false);
        }
        return ReminderServiceImpl.toResponse(reminders.save(reminder));
    }

    @Transactional(readOnly = true)
    public ReminderResponse triggerNow(CustomUserDetails actor, String reminderId) {
        if (actor.role() != UserRole.FAMILY_MEMBER && actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }
        Reminder reminder = reminders.findById(reminderId).orElseThrow(ResourceNotFoundException::new);
        access.requireElderAccess(actor, reminder.getElder().getId());
        manualTriggeredIds.add(reminderId);
        log.info("UC-26 manual trigger queued for reminder {}", reminderId);
        return ReminderServiceImpl.toResponse(reminder);
    }

    public static boolean isDueNow(Reminder reminder, LocalDateTime now) {
        if (reminder == null || !Boolean.TRUE.equals(reminder.getIsActive())) {
            return false;
        }
        LocalDate today = now.toLocalDate();
        if (reminder.getLastRemindedAt() != null
                && !reminder.getLastRemindedAt().toLocalDate().isBefore(today)) {
            return false;
        }
        LocalTime scheduled;
        try {
            scheduled = LocalTime.parse(reminder.getRemindTime());
        } catch (DateTimeParseException ex) {
            return false;
        }
        LocalDateTime scheduledDateTime = LocalDateTime.of(today, scheduled);
        long diffSeconds = Duration.between(scheduledDateTime, now).getSeconds();
        return diffSeconds >= 0 && diffSeconds <= DUE_WINDOW_MINUTES * 60L;
    }

    private String resolveVoiceProviderId(String elderId) {
        return companionSettings.findByElderId(elderId)
                .map(AiCompanionSetting::getVoiceProfileId)
                .flatMap(voiceProfiles::findById)
                .map(AiVoiceProfile::getProviderVoiceId)
                .orElse("vi-VN-Neural2-A");
    }

    private double resolveSpeechRate(String elderId) {
        return companionSettings.findByElderId(elderId)
                .map(AiCompanionSetting::getSpeechRate)
                .map(Number::doubleValue)
                .orElse(0.90);
    }
}
