package com.carenest.backend;

import com.carenest.backend.ai.CompanionIntent;
import com.carenest.backend.ai.CompanionResponseGuardrail;
import com.carenest.backend.ai.CompanionSafetyClassifier;
import com.carenest.backend.ai.FewShotDatasetLoader;
import com.carenest.backend.ai.VoiceCareRequestParser;
import com.carenest.backend.entity.Reminder;
import com.carenest.backend.integration.googlecloud.GoogleCloudSpeechClient;
import com.carenest.backend.service.impl.WatchReminderDeliveryService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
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

    @Test
    void uc29ParserExtractsDurationAndWorkloadWithoutConfusingClockTime() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 10, 10, 0);

        var missingScope = parser.parse("Đặt người dọn dẹp 9 giờ sáng mai", now);
        assertThat(missingScope.hasExplicitService()).isTrue();
        assertThat(missingScope.hasExplicitTime()).isTrue();
        assertThat(missingScope.hasExplicitDuration()).isFalse();
        assertThat(missingScope.hasWorkload()).isFalse();
        assertThat(missingScope.requestedTime()).isEqualTo(LocalDateTime.of(2026, 12, 11, 9, 0));

        var withHoursAndWorkload = parser.parse("Đặt dọn dẹp làm 2 tiếng rưỡi dọn 2 phòng ngủ lúc 8 giờ sáng mai", now);
        assertThat(withHoursAndWorkload.hasExplicitDuration()).isTrue();
        assertThat(withHoursAndWorkload.durationMinutes()).isEqualTo(150);
        assertThat(withHoursAndWorkload.hasWorkload()).isTrue();
        assertThat(withHoursAndWorkload.workloadSummary()).contains("2 phòng ngủ");
        assertThat(withHoursAndWorkload.requestedTime()).isEqualTo(LocalDateTime.of(2026, 12, 11, 8, 0));

        var wordHours = parser.parse("Làm hai tiếng lau nhà và bếp", now);
        assertThat(wordHours.hasExplicitDuration()).isTrue();
        assertThat(wordHours.durationMinutes()).isEqualTo(120);
        assertThat(wordHours.hasExplicitTime()).isFalse();
        assertThat(wordHours.workloadSummary()).contains("lau nhà").contains("bếp");

        assertThat(parser.estimateDurationMinutes("Dọn dẹp không gian sinh hoạt", "1 phòng ngủ", 120))
                .isEqualTo(60);
        assertThat(parser.estimateDurationMinutes("Dọn dẹp không gian sinh hoạt", "2 phòng ngủ", 120))
                .isEqualTo(120);
        assertThat(parser.estimateDurationMinutes("Dọn dẹp không gian sinh hoạt", "cả nhà 2 tầng", 120))
                .isEqualTo(180);

        var longPhrase = parser.parse("đặt lịch trong vòng 2 tiếng dọn dẹp phòng khách và phòng vệ sinh", now);
        assertThat(longPhrase.hasExplicitService()).isTrue();
        assertThat(longPhrase.hasExplicitDuration()).isTrue();
        assertThat(longPhrase.durationMinutes()).isEqualTo(120);
        assertThat(longPhrase.workloadSummary()).contains("phòng khách").contains("phòng vệ sinh");

        var evening6pm = parser.parse("đặt lịch vào 6h tối thời gian làm việc là 2 tiếng", now);
        assertThat(evening6pm.hasExplicitTime()).isTrue();
        assertThat(evening6pm.requestedTime()).isEqualTo(LocalDateTime.of(2026, 12, 10, 18, 0));
        assertThat(evening6pm.hasExplicitDuration()).isTrue();
        assertThat(evening6pm.durationMinutes()).isEqualTo(120);

        var wordHourAndTrongVong = parser.parse("đặt lịch dọn dẹp trong vòng 2 giờ lúc sáu giờ tối", now);
        assertThat(wordHourAndTrongVong.hasExplicitService()).isTrue();
        assertThat(wordHourAndTrongVong.hasExplicitTime()).isTrue();
        assertThat(wordHourAndTrongVong.requestedTime()).isEqualTo(LocalDateTime.of(2026, 12, 10, 18, 0));
        assertThat(wordHourAndTrongVong.hasExplicitDuration()).isTrue();
        assertThat(wordHourAndTrongVong.durationMinutes()).isEqualTo(120);

        assertThat(parser.formatDisplayTime(LocalDateTime.of(2026, 12, 17, 8, 0)))
                .isEqualTo("8 giờ sáng ngày 17/12");
        assertThat(parser.formatDisplayTime(LocalDateTime.of(2026, 12, 17, 15, 30)))
                .isEqualTo("3 giờ rưỡi chiều ngày 17/12");
        assertThat(parser.formatDisplayTime(LocalDateTime.of(2026, 12, 17, 19, 15)))
                .isEqualTo("7 giờ 15 phút tối ngày 17/12");
    }

    @Test
    void guardrailReplacesAmPmWithPureVietnameseAndSttJoinsAllSegments() {
        var guardrail = new CompanionResponseGuardrail();
        assertThat(guardrail.sanitize("Bác muốn đặt 8 giờ AM or PM ạ?", "Bác", "Con"))
                .isEqualTo("Bác muốn đặt 8 giờ sáng hoặc chiều ạ?");
        assertThat(guardrail.sanitize("Con đặt lịch lúc 8:00 AM và nhắc lại lúc 2:30 PM nhé.", "Bác", "Con"))
                .isEqualTo("Con đặt lịch lúc 8 giờ sáng và nhắc lại lúc 2 giờ 30 phút chiều nhé.");

        String transcript = GoogleCloudSpeechClient.extractTranscript(Map.of(
                "results", List.of(
                        Map.of("alternatives", List.of(Map.of("transcript", "đặt lịch trong vòng 2 tiếng"))),
                        Map.of("alternatives", List.of(Map.of("transcript", "dọn dẹp phòng khách và phòng vệ sinh")))
                )
        ));
        assertThat(transcript).isEqualTo("đặt lịch trong vòng 2 tiếng dọn dẹp phòng khách và phòng vệ sinh");
    }

    @Test
    void voiceCareRequestParserHandlesTimeRangesAndDayBoundaries() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 10, 9, 0);

        var crossMeridiem = parser.parse("đặt dọn nhà từ 11 giờ đến 1 giờ chiều", now);
        assertThat(crossMeridiem.hasExplicitTime()).isTrue();
        assertThat(crossMeridiem.requestedTime()).isEqualTo(LocalDateTime.of(2026, 12, 10, 11, 0));
        assertThat(crossMeridiem.durationMinutes()).isEqualTo(120);

        var explicitPeriods = parser.parse("đặt nấu ăn ngày mai từ 9 giờ sáng đến 1 giờ chiều", now);
        assertThat(explicitPeriods.hasExplicitTime()).isTrue();
        assertThat(explicitPeriods.requestedTime()).isEqualTo(LocalDateTime.of(2026, 12, 11, 9, 0));
        assertThat(explicitPeriods.durationMinutes()).isEqualTo(240);

        var afternoonRange = parser.parse("đặt dọn nhà ngày mai từ 2 giờ đến 4 giờ chiều", now);
        assertThat(afternoonRange.requestedTime()).isEqualTo(LocalDateTime.of(2026, 12, 11, 14, 0));
        assertThat(afternoonRange.durationMinutes()).isEqualTo(120);

        var leadingNay = parser.parse("nay lúc 4 giờ chiều qua dọn nhà 1 tiếng", now);
        assertThat(leadingNay.requestedTime()).isEqualTo(LocalDateTime.of(2026, 12, 10, 16, 0));

        var genericHienNay = parser.parse("hiện nay bà hay quên, đặt nhắc uống thuốc lúc 8 giờ sáng", now);
        assertThat(genericHienNay.requestedTime()).isEqualTo(LocalDateTime.of(2026, 12, 11, 8, 0));
    }
}
