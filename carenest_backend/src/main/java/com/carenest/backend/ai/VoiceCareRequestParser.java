package com.carenest.backend.ai;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * UC-29: Extracts intent (CREATE / REVISE / CANCEL), care service name, and requested time
 * from natural Vietnamese voice transcripts spoken on the Smartwatch.
 */
@Component
public class VoiceCareRequestParser {
    public enum Operation {
        CREATE,
        REVISE,
        CANCEL,
        INQUIRY
    }

    public record ParsedDraftCommand(
            Operation operation,
            String serviceName,
            LocalDateTime requestedTime,
            boolean hasExplicitService,
            boolean hasExplicitTime) {}

    private static final Pattern HOUR_MINUTE_PATTERN =
            Pattern.compile("(\\d{1,2})\\s*(?:giờ|h|:)\\s*(\\d{1,2}|rưỡi)?");

    private static final DateTimeFormatter DISPLAY_TIME = DateTimeFormatter.ofPattern("HH:mm 'ngày' dd/MM");

    public ParsedDraftCommand parse(String utterance, LocalDateTime now) {
        String text = utterance == null ? "" : utterance.toLowerCase(Locale.ROOT).trim();

        Operation operation = detectOperation(text);
        String detectedService = detectService(text);
        boolean hasExplicitService = detectedService != null;
        String serviceName = hasExplicitService ? detectedService : "Chăm sóc tại nhà";

        TimeExtraction timeExtraction = extractDateTime(text, now);
        return new ParsedDraftCommand(
                operation,
                serviceName,
                timeExtraction.dateTime(),
                hasExplicitService,
                timeExtraction.explicit());
    }

    public String formatDisplayTime(LocalDateTime time) {
        return time.format(DISPLAY_TIME);
    }

    private Operation detectOperation(String text) {
        if (containsAny(text, List.of(
                "hủy lịch", "huỷ lịch", "hủy yêu cầu", "huỷ yêu cầu",
                "không đặt nữa", "thôi không đặt", "bỏ lịch", "bỏ yêu cầu"))) {
            return Operation.CANCEL;
        }
        if (containsAny(text, List.of(
                "đổi giờ", "đổi sang", "chuyển sang", "chuyển giờ",
                "sửa lại", "sửa lịch", "đổi lịch", "dời sang", "đổi thành", "thay đổi"))) {
            return Operation.REVISE;
        }
        if (containsAny(text, List.of(
                "có lịch chăm sóc", "mấy giờ chăm sóc viên", "ai là người đến",
                "xem lịch chăm sóc", "đã duyệt chưa", "có ai qua", "có ai đến"))) {
            return Operation.INQUIRY;
        }
        return Operation.CREATE;
    }

    private String detectService(String text) {
        if (containsAny(text, List.of("tắm", "vệ sinh", "gội đầu"))) {
            return "Tắm rửa & vệ sinh cá nhân";
        }
        if (containsAny(text, List.of("dọn nhà", "dọn dẹp", "lau nhà", "giặt", "việc nhà"))) {
            return "Dọn dẹp nhà cửa";
        }
        if (containsAny(text, List.of("đi chợ", "mua nhu yếu phẩm"))) {
            return "Đi chợ và mua nhu yếu phẩm";
        }
        if (containsAny(text, List.of("hỗ trợ ăn uống", "giúp ăn"))) {
            return "Hỗ trợ ăn uống";
        }
        if (containsAny(text, List.of("nấu ăn", "nấu cơm", "bữa ăn"))) {
            return "Nấu ăn & dinh dưỡng";
        }
        if (containsAny(text, List.of("đi khám", "bệnh viện", "phòng khám", "bác sĩ"))) {
            return "Đưa đi khám bệnh";
        }
        if (containsAny(text, List.of("xoa bóp", "massage", "vật lý trị liệu", "tập đi"))) {
            return "Xoa bóp & hỗ trợ vận động";
        }
        return detectReminderOrCompanionship(text);
    }

    static String detectReminderOrCompanionship(String text) {
        if (text.contains("nhắc") && text.contains("uống thuốc")) {
            return "Nhắc nhở uống thuốc";
        }
        if (containsAny(text, List.of("đi dạo", "đi chơi"))) {
            return "Đồng hành đi dạo và đi chơi";
        }
        if (containsAny(text, List.of("trò chuyện", "nói chuyện cùng", "nói chuyện với"))) {
            return "Đồng hành và trò chuyện";
        }
        return null;
    }

    private record TimeExtraction(LocalDateTime dateTime, boolean explicit) {}

    private TimeExtraction extractDateTime(String text, LocalDateTime now) {
        LocalDate date = now.toLocalDate();
        boolean hasDayKeyword = false;

        if (containsAny(text, List.of("ngày kia", "mốt"))) {
            date = date.plusDays(2);
            hasDayKeyword = true;
        } else if (containsAny(text, List.of("ngày mai", "sáng mai", "trưa mai", "chiều mai", "tối mai", " mai"))) {
            date = date.plusDays(1);
            hasDayKeyword = true;
        } else if (containsAny(text, List.of("hôm nay", "sáng nay", "trưa nay", "chiều nay", "tối nay"))) {
            hasDayKeyword = true;
        }

        boolean isAfternoonOrEvening = containsAny(text, List.of("chiều", "tối", "đêm"));
        boolean isMorning = text.contains("sáng");
        boolean isNoon = text.contains("trưa");

        Matcher matcher = HOUR_MINUTE_PATTERN.matcher(text);
        if (matcher.find()) {
            int hour = Integer.parseInt(matcher.group(1));
            String minRaw = matcher.group(2);
            int minute = 0;
            if ("rưỡi".equals(minRaw)) {
                minute = 30;
            } else if (minRaw != null && !minRaw.isBlank()) {
                minute = Math.min(59, Integer.parseInt(minRaw));
            }

            if (isAfternoonOrEvening && hour >= 1 && hour < 12) {
                hour += 12;
            } else if (isNoon && hour >= 1 && hour <= 3) {
                hour += 12;
            }
            hour = Math.max(0, Math.min(23, hour));

            LocalDateTime result = LocalDateTime.of(date, LocalTime.of(hour, minute));
            if (!hasDayKeyword && !result.isAfter(now)) {
                result = result.plusDays(1);
            }
            return new TimeExtraction(result, true);
        }

        if (isMorning) {
            LocalDateTime result = LocalDateTime.of(hasDayKeyword ? date : date.plusDays(1), LocalTime.of(8, 30));
            return new TimeExtraction(result, true);
        }
        if (isNoon) {
            LocalDateTime result = LocalDateTime.of(date, LocalTime.of(11, 30));
            if (!hasDayKeyword && !result.isAfter(now)) {
                result = result.plusDays(1);
            }
            return new TimeExtraction(result, true);
        }
        if (text.contains("chiều")) {
            LocalDateTime result = LocalDateTime.of(date, LocalTime.of(15, 0));
            if (!hasDayKeyword && !result.isAfter(now)) {
                result = result.plusDays(1);
            }
            return new TimeExtraction(result, true);
        }
        if (text.contains("tối")) {
            LocalDateTime result = LocalDateTime.of(date, LocalTime.of(19, 0));
            if (!hasDayKeyword && !result.isAfter(now)) {
                result = result.plusDays(1);
            }
            return new TimeExtraction(result, true);
        }
        if (hasDayKeyword) {
            return new TimeExtraction(LocalDateTime.of(date, LocalTime.of(9, 0)), true);
        }
        return new TimeExtraction(LocalDateTime.of(now.toLocalDate().plusDays(1), LocalTime.of(9, 0)), false);
    }

    private static boolean containsAny(String text, List<String> keywords) {
        for (String kw : keywords) {
            if (text.contains(kw)) {
                return true;
            }
        }
        return false;
    }
}
