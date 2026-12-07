package com.carenest.backend.module.reminder.controller;

import com.carenest.backend.common.ApiResponse;
import com.carenest.backend.integration.googlecloud.GoogleCloudSpeechClient;
import com.carenest.backend.module.reminder.entity.Reminder;
import com.carenest.backend.module.reminder.repository.ReminderRepository;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/reminders")
public class ReminderController {

    private final ReminderRepository reminderRepo;
    private final GoogleCloudSpeechClient googleSpeechClient;

    public ReminderController(ReminderRepository reminderRepo, GoogleCloudSpeechClient googleSpeechClient) {
        this.reminderRepo = reminderRepo;
        this.googleSpeechClient = googleSpeechClient;
    }

    @GetMapping("/elders/{elderId}")
    public ApiResponse<List<Reminder>> listByElder(@PathVariable String elderId) {
        return ApiResponse.ok(reminderRepo.findByElderIdAndIsActiveTrueOrderByRemindTimeAsc(elderId));
    }

    @PostMapping
    public ApiResponse<Reminder> create(@RequestBody Reminder req) {
        return ApiResponse.ok("Tạo lịch nhắc thành công", reminderRepo.save(req));
    }

    @PostMapping("/{id}/deliver-voice")
    public ApiResponse<Map<String, Object>> deliverVoice(@PathVariable String id) {
        Reminder reminder = reminderRepo.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy lịch nhắc: " + id));
        String audioBase64 = googleSpeechClient.textToSpeechBase64(
                reminder.getVoicePromptText(), "vi-VN-Neural2-A", 0.90);
        reminder.setLastRemindedAt(LocalDateTime.now());
        reminderRepo.save(reminder);
        return ApiResponse.ok(Map.of(
                "reminderId", reminder.getId(),
                "title", reminder.getReminderTitle(),
                "voicePromptText", reminder.getVoicePromptText(),
                "audioBase64", audioBase64
        ));
    }
}
