package com.carenest.backend;

import com.carenest.backend.ai.CompanionIntent;
import com.carenest.backend.ai.CompanionSafetyClassifier;
import com.carenest.backend.ai.FewShotDatasetLoader;
import com.carenest.backend.ai.VoiceCareRequestParser;
import com.carenest.backend.entity.Reminder;
import com.carenest.backend.service.impl.WatchReminderDeliveryService;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class Iteration2VoiceAndReminderTest {
    private final CompanionSafetyClassifier classifier = new CompanionSafetyClassifier();
    private final VoiceCareRequestParser parser = new VoiceCareRequestParser();

    @Test
    void uc26IsDueNowMatchesWithinTwoMinuteWindowAndPreventsSameDayDuplicate() {
        Reminder reminder = new Reminder();
        reminder.setRemindTime("08:00");
        reminder.setIsActive(true);
        reminder.setIsDailyFixed(true);

        LocalDateTime before = LocalDateTime.of(2026, 12, 10, 7, 59, 0);
        LocalDateTime exact = LocalDateTime.of(2026, 12, 10, 8, 1, 0);
        LocalDateTime late = LocalDateTime.of(2026, 12, 10, 8, 3, 0);

        assertThat(WatchReminderDeliveryService.isDueNow(reminder, before)).isFalse();
        assertThat(WatchReminderDeliveryService.isDueNow(reminder, exact)).isTrue();
        assertThat(WatchReminderDeliveryService.isDueNow(reminder, late)).isFalse();

        // Already reminded today -> must not fire again today
        reminder.setLastRemindedAt(LocalDateTime.of(2026, 12, 10, 8, 0, 20));
        assertThat(WatchReminderDeliveryService.isDueNow(reminder, exact)).isFalse();

        // Reminded yesterday -> fires again today
        reminder.setLastRemindedAt(LocalDateTime.of(2026, 12, 9, 8, 0, 20));
        assertThat(WatchReminderDeliveryService.isDueNow(reminder, exact)).isTrue();

        // Inactive reminder -> never fires
        reminder.setIsActive(false);
        assertThat(WatchReminderDeliveryService.isDueNow(reminder, exact)).isFalse();
    }

    @Test
    void uc29VoiceCareRequestParserHandlesCreateReviseAndCancel() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 10, 10, 0);

        var createClass = classifier.classify("Đặt lịch dọn nhà 9 giờ sáng mai", 76, 98, false);
        assertThat(createClass.intent()).isEqualTo(CompanionIntent.DAT_DICH_VU);

        var createCmd = parser.parse("Đặt lịch dọn nhà 9 giờ sáng mai", now);
        assertThat(createCmd.operation()).isEqualTo(VoiceCareRequestParser.Operation.CREATE);
        assertThat(createCmd.serviceName()).isEqualTo("Dọn dẹp nhà cửa");
        assertThat(createCmd.requestedTime()).isEqualTo(LocalDateTime.of(2026, 12, 11, 9, 0));

        var reviseClass = classifier.classify("Đổi sang 3 giờ rưỡi chiều mai", 76, 98, false);
        assertThat(reviseClass.intent()).isEqualTo(CompanionIntent.DAT_DICH_VU);

        var reviseCmd = parser.parse("Đổi sang 3 giờ rưỡi chiều mai", now);
        assertThat(reviseCmd.operation()).isEqualTo(VoiceCareRequestParser.Operation.REVISE);
        assertThat(reviseCmd.hasExplicitService()).isFalse();
        assertThat(reviseCmd.hasExplicitTime()).isTrue();
        assertThat(reviseCmd.requestedTime()).isEqualTo(LocalDateTime.of(2026, 12, 11, 15, 30));

        var reviseServiceCmd = parser.parse("Sửa lịch thành nấu ăn nhé", now);
        assertThat(reviseServiceCmd.operation()).isEqualTo(VoiceCareRequestParser.Operation.REVISE);
        assertThat(reviseServiceCmd.serviceName()).isEqualTo("Nấu ăn & dinh dưỡng");
        assertThat(reviseServiceCmd.hasExplicitTime()).isFalse();

        var cancelClass = classifier.classify("Hủy lịch vừa đặt đi con", 76, 98, false);
        assertThat(cancelClass.intent()).isEqualTo(CompanionIntent.DAT_DICH_VU);

        var cancelCmd = parser.parse("Hủy lịch vừa đặt đi con", now);
        assertThat(cancelCmd.operation()).isEqualTo(VoiceCareRequestParser.Operation.CANCEL);
    }

    @Test
    void expandedDatasetMatchesAllEightUseCasesAccurately() {
        FewShotDatasetLoader loader = new FewShotDatasetLoader();
        FewShotDatasetLoader.ReplyStyle style = FewShotDatasetLoader.ReplyStyle.of("Con", "Bố");

        assertThat(loader.totalLoaded()).isGreaterThanOrEqualTo(280);

        // UC-25 (ảnh 2 của người dùng)
        var medClass = classifier.classify("lịch uống thuốc hôm nay của tôi như thế nào", 76, 98, false);
        assertThat(medClass.intent()).isEqualTo(CompanionIntent.NHAC_THUOC);
        String medReply = loader.findBestReply(medClass.intent(), medClass.severity(),
                "lịch uống thuốc hôm nay của tôi như thế nào", style).orElse("");
        assertThat(medReply.toLowerCase()).contains("uống thuốc");

        // UC-29 (ảnh 1 của người dùng)
        var bookClass = classifier.classify("Đặt lịch người đến vệ sinh cá nhân vào ngày mai", 76, 98, false);
        assertThat(bookClass.intent()).isEqualTo(CompanionIntent.DAT_DICH_VU);
        var bookCmd = parser.parse("Đặt lịch người đến vệ sinh cá nhân vào ngày mai",
                LocalDateTime.of(2026, 12, 10, 8, 50));
        assertThat(bookCmd.operation()).isEqualTo(VoiceCareRequestParser.Operation.CREATE);
        assertThat(bookCmd.serviceName()).isEqualTo("Tắm rửa & vệ sinh cá nhân");

        // UC-27 Snooze
        var snoozeClass = classifier.classify("Cho tôi hoãn 10 phút nữa nhắc lại nhé", 76, 98, false);
        assertThat(snoozeClass.intent()).isEqualTo(CompanionIntent.NHAC_THUOC);
        String snoozeReply = loader.findBestReply(snoozeClass.intent(), snoozeClass.severity(),
                "Cho tôi hoãn 10 phút nữa nhắc lại nhé", style).orElse("");
        assertThat(snoozeReply.toLowerCase()).contains("hoãn");

        // UC-28 Inquiry (must NOT trigger CREATE draft)
        var scheduleClass = classifier.classify("Hôm nay có lịch chăm sóc nào không?", 76, 98, false);
        assertThat(scheduleClass.intent()).isEqualTo(CompanionIntent.DAT_DICH_VU);
        var scheduleCmd = parser.parse("Hôm nay có lịch chăm sóc nào không?",
                LocalDateTime.of(2026, 12, 10, 8, 50));
        assertThat(scheduleCmd.operation()).isEqualTo(VoiceCareRequestParser.Operation.INQUIRY);
        String scheduleReply = loader.findBestReply(scheduleClass.intent(), scheduleClass.severity(),
                "Hôm nay có lịch chăm sóc nào không?", style).orElse("");
        assertThat(scheduleReply.toLowerCase()).contains("lịch chăm sóc");

        // UC-24 Summary
        String summaryReply = loader.findBestReply(CompanionIntent.TRO_CHUYEN_CHUNG,
                classifier.classify("Tóm tắt hoạt động hôm nay của tôi đi", 76, 98, false).severity(),
                "Tóm tắt hoạt động hôm nay của tôi đi", style).orElse("");
        assertThat(summaryReply.toLowerCase()).contains("tóm tắt");

        // UC-21 Settings
        var aiClass = classifier.classify("Con nói chậm lại một chút được không?", 76, 98, false);
        assertThat(aiClass.intent()).isEqualTo(CompanionIntent.HOI_VE_AI);
        String aiReply = loader.findBestReply(aiClass.intent(), aiClass.severity(),
                "Con nói chậm lại một chút được không?", style).orElse("");
        assertThat(aiReply.toLowerCase()).contains("chậm");
    }
}
