package com.carenest.backend.ai;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * UC-29: Extracts intent (CREATE / REVISE / CANCEL / INQUIRY), care service name,
 * requested start time, working duration, and workload scope from natural Vietnamese
 * voice transcripts spoken on the Smartwatch.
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
            boolean hasExplicitTime,
            Integer durationMinutes,
            String workloadSummary) {

        public ParsedDraftCommand(
                Operation operation,
                String serviceName,
                LocalDateTime requestedTime,
                boolean hasExplicitService,
                boolean hasExplicitTime) {
            this(operation, serviceName, requestedTime, hasExplicitService, hasExplicitTime, null, null);
        }

        public boolean hasExplicitDuration() {
            return durationMinutes != null && durationMinutes > 0;
        }

        public boolean hasWorkload() {
            return workloadSummary != null && !workloadSummary.isBlank();
        }
    }

    private static final Pattern HOUR_MINUTE_PATTERN =
            Pattern.compile("(\\d{1,2})\\s*(?:giờ|h|:)\\s*(\\d{1,2}|rưỡi)?");

    private static final Pattern WORD_HOUR_MINUTE_PATTERN = Pattern.compile(
            "(?<![\\p{L}\\p{M}])(mười hai|mười một|mười|chín|tám|bảy|sáu|năm|bốn|ba|hai|một)\\s*giờ(?:\\s*(rưỡi|\\d{1,2}))?(?![\\p{L}\\p{M}])");

    private static final Pattern DURATION_TIENG_PATTERN = Pattern.compile(
            "(\\d+(?:[.,]\\d+)?)\\s*(?:tiếng|t)(?:\\s*(rưỡi|30\\s*phút))?(?![\\p{L}\\p{M}])");

    private static final Pattern DURATION_GIO_PATTERN = Pattern.compile(
            "(?:(?:thời gian làm việc(?:\\s+là)?|làm việc(?:\\s+là)?|trong vòng|làm|thuê|trong|khoảng|tầm|mất|kéo dài|đặt|thêm|còn|thành|lên|xuống)\\s+)?"
                    + "(\\d+(?:[.,]\\d+)?)\\s*(?:giờ|h)(?:\\s*(rưỡi))?"
                    + "(?:\\s*(đồng hồ|liền|thôi))?");

    private static final Pattern DURATION_WORD_PATTERN = Pattern.compile(
            "(nửa|một|hai|ba|bốn|năm|sáu|bảy|tám)\\s*(tiếng|giờ)(?:\\s*(rưỡi))?");

    private static final Pattern DURATION_MINUTE_PATTERN = Pattern.compile(
            "(?<!(?:giờ|h|:)\\s?)(\\d{1,3})\\s*(?:phút|p)(?![\\p{L}\\p{M}])");

    private static final Pattern ROOM_COUNT_PATTERN = Pattern.compile(
            "(\\d+|một|hai|ba|bốn|năm|sáu)\\s*(phòng(?:\\s*(?:ngủ|khách|bếp|tắm|vệ sinh|thờ))?|tầng|lầu|gian|bữa|món)");

    private static final Pattern AREA_PATTERN = Pattern.compile(
            "(\\d+)\\s*(m2|m²|mét vuông|mét)");

    private static final List<String> WORKLOAD_PHRASES = List.of(
            "cả nhà", "toàn bộ nhà", "tổng vệ sinh",
            "phòng khách", "phòng ngủ", "phòng ăn", "phòng thờ", "nhà bếp", "khu bếp", "phòng bếp", "bếp",
            "phòng vệ sinh", "nhà vệ sinh", "khu vệ sinh", "phòng tắm", "toilet",
            "ban công", "cầu thang", "sân thượng", "sân vườn", "sân",
            "lau nhà", "quét nhà", "hút bụi", "giặt giũ", "giặt đồ", "giặt chăn",
            "phơi đồ", "gấp quần áo", "rửa bát", "rửa chén", "lau dọn",
            "sơ sơ", "nhẹ nhàng", "kỹ càng", "sạch sẽ",
            "nấu cơm", "nấu canh", "chuẩn bị bữa", "mua rau", "mua thịt", "mua đồ",
            "khám tổng quát", "tái khám", "lấy thuốc", "xét nghiệm",
            "xoa bóp vai", "xoa bóp chân", "xoa bóp lưng");

    private static final Map<String, Double> NUMBER_WORDS = Map.ofEntries(
            Map.entry("nửa", 0.5),
            Map.entry("một", 1.0),
            Map.entry("hai", 2.0),
            Map.entry("ba", 3.0),
            Map.entry("bốn", 4.0),
            Map.entry("năm", 5.0),
            Map.entry("sáu", 6.0),
            Map.entry("bảy", 7.0),
            Map.entry("tám", 8.0),
            Map.entry("chín", 9.0),
            Map.entry("mười", 10.0),
            Map.entry("mười một", 11.0),
            Map.entry("mười hai", 12.0));

    private static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("dd/MM");

    public ParsedDraftCommand parse(String utterance, LocalDateTime now) {
        String text = normalize(utterance);

        Operation operation = detectOperation(text);
        String detectedService = detectService(text);
        boolean hasExplicitService = detectedService != null;
        String serviceName = hasExplicitService ? detectedService : "Chăm sóc tại nhà";

        TimeExtraction timeExtraction = extractDateTime(text, now);
        Integer durationMinutes = extractDurationMinutes(text);
        String workloadSummary = extractWorkloadSummary(text);

        return new ParsedDraftCommand(
                operation,
                serviceName,
                timeExtraction.dateTime(),
                hasExplicitService,
                timeExtraction.explicit(),
                durationMinutes,
                workloadSummary);
    }

    public String formatDisplayTime(LocalDateTime time) {
        return formatVietnameseHour(time) + " ngày " + time.format(DISPLAY_DATE);
    }

    public static String formatVietnameseHour(LocalDateTime time) {
        int hour24 = time.getHour();
        int minute = time.getMinute();
        String period;
        int displayHour;
        if (hour24 == 0) {
            displayHour = 12;
            period = "đêm";
        } else if (hour24 < 11) {
            displayHour = hour24;
            period = "sáng";
        } else if (hour24 == 11 || hour24 == 12) {
            displayHour = hour24;
            period = "trưa";
        } else if (hour24 < 18) {
            displayHour = hour24 - 12;
            period = "chiều";
        } else {
            displayHour = hour24 - 12;
            period = "tối";
        }
        if (minute == 0) {
            return displayHour + " giờ " + period;
        }
        if (minute == 30) {
            return displayHour + " giờ rưỡi " + period;
        }
        return displayHour + " giờ " + minute + " phút " + period;
    }

    /**
     * Ước lượng thời lượng phù hợp (phút) dựa trên khối lượng công việc nếu người dùng chưa nói số tiếng.
     */
    public int estimateDurationMinutes(String serviceName, String workloadSummary, int catalogDefaultMinutes) {
        String norm = normalize(workloadSummary);
        if (norm.isBlank()) {
            return Math.max(30, catalogDefaultMinutes);
        }
        if (containsAny(norm, List.of("cả nhà", "toàn bộ", "tổng vệ sinh"))) {
            return 180;
        }
        Matcher areaMatcher = AREA_PATTERN.matcher(norm);
        if (areaMatcher.find()) {
            int area = Integer.parseInt(areaMatcher.group(1));
            if (area >= 90) return 180;
            if (area >= 45) return 120;
            return 60;
        }
        int totalRoomsOrFloors = 0;
        boolean hasFloor = false;
        Matcher roomMatcher = ROOM_COUNT_PATTERN.matcher(norm);
        while (roomMatcher.find()) {
            int count = parseCountToken(roomMatcher.group(1));
            String unit = roomMatcher.group(2);
            if (unit.startsWith("tầng") || unit.startsWith("lầu")) {
                hasFloor = true;
            }
            totalRoomsOrFloors += count;
        }
        if (hasFloor && totalRoomsOrFloors >= 2) {
            return 180;
        }
        if (totalRoomsOrFloors >= 3) {
            return 180;
        }
        if (totalRoomsOrFloors == 2) {
            return 120;
        }
        if (totalRoomsOrFloors == 1 && !norm.contains("bếp") && !norm.contains("giặt")) {
            return 60;
        }

        int taskAreas = 0;
        for (String areaKey : List.of(
                "phòng khách", "phòng ngủ", "phòng ăn", "bếp", "phòng vệ sinh",
                "nhà vệ sinh", "phòng tắm", "giặt", "sân", "cầu thang")) {
            if (norm.contains(areaKey)) {
                taskAreas++;
            }
        }
        if (taskAreas >= 3) return 180;
        if (taskAreas == 2) return 120;
        if (containsAny(norm, List.of("sơ sơ", "nhẹ nhàng", "ít thôi"))) return 60;
        if (containsAny(norm, List.of("kỹ", "sạch sẽ"))) return 120;
        if (taskAreas == 1) return 60;

        if ("Chuẩn bị bữa ăn".equals(serviceName) || "Nấu ăn & dinh dưỡng".equals(serviceName)) {
            return 60;
        }
        return Math.max(30, catalogDefaultMinutes);
    }

    private Operation detectOperation(String text) {
        if (containsAny(text, List.of(
                "hủy lịch", "huỷ lịch", "hủy yêu cầu", "huỷ yêu cầu",
                "không đặt nữa", "thôi không đặt", "bỏ lịch", "bỏ yêu cầu", "thôi không thuê"))) {
            return Operation.CANCEL;
        }
        if (containsAny(text, List.of(
                "đổi giờ", "đổi sang", "chuyển sang", "chuyển giờ",
                "sửa lại", "sửa lịch", "đổi lịch", "dời sang", "đổi thành", "thay đổi",
                "tăng lên", "giảm xuống", "giảm còn", "sửa thành"))) {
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
        if (containsAny(text, List.of("tắm", "vệ sinh cá nhân", "gội đầu"))) {
            return "Tắm rửa & vệ sinh cá nhân";
        }
        if (containsAny(text, List.of("dọn nhà", "dọn dẹp", "dọn cả nhà", "dọn phòng", "dọn bếp",
                "lau nhà", "lau dọn", "quét nhà", "giặt", "việc nhà", "vệ sinh phòng", "vệ sinh nhà"))) {
            return "Dọn dẹp nhà cửa";
        }
        if (containsAny(text, List.of("đi chợ", "mua nhu yếu phẩm", "mua đồ ăn", "mua thực phẩm"))) {
            return "Đi chợ và mua nhu yếu phẩm";
        }
        if (containsAny(text, List.of("hỗ trợ ăn uống", "giúp ăn"))) {
            return "Hỗ trợ ăn uống";
        }
        if (containsAny(text, List.of("nấu ăn", "nấu cơm", "bữa ăn", "chuẩn bị bữa"))) {
            return "Nấu ăn & dinh dưỡng";
        }
        if (containsAny(text, List.of("đi khám", "bệnh viện", "phòng khám", "bác sĩ"))) {
            return "Đưa đi khám bệnh";
        }
        if (containsAny(text, List.of("xoa bóp", "massage", "vật lý trị liệu", "tập đi", "vận động"))) {
            return "Xoa bóp & hỗ trợ vận động";
        }
        return detectReminderOrCompanionship(text);
    }

    static String detectReminderOrCompanionship(String text) {
        if (text.contains("nhắc") && text.contains("uống thuốc")) {
            return "Nhắc nhở uống thuốc";
        }
        if (containsAny(text, List.of("đồng hành", "đi dạo", "đi chơi"))) {
            return "Đồng hành đi dạo và đi chơi";
        }
        if (containsAny(text, List.of("trò chuyện", "nói chuyện cùng", "nói chuyện với"))) {
            return "Đồng hành và trò chuyện";
        }
        return null;
    }

    private Integer extractDurationMinutes(String text) {
        if (text.contains("nửa tiếng") || text.contains("nửa giờ")) {
            return 30;
        }
        if (text.contains("nửa ngày")) {
            return 240;
        }
        if (containsAny(text, List.of("cả buổi", "một buổi"))) {
            return 180;
        }

        Matcher tiengMatcher = DURATION_TIENG_PATTERN.matcher(text);
        if (tiengMatcher.find()) {
            double hours = Double.parseDouble(tiengMatcher.group(1).replace(',', '.'));
            if (tiengMatcher.group(2) != null) {
                hours += 0.5;
            }
            return clampDuration((int) Math.round(hours * 60.0));
        }

        Matcher wordMatcher = DURATION_WORD_PATTERN.matcher(text);
        while (wordMatcher.find()) {
            String unit = wordMatcher.group(2);
            if ("giờ".equals(unit) && isLikelyClockTimeContext(text, wordMatcher.start(), wordMatcher.end())) {
                continue;
            }
            double hours = NUMBER_WORDS.getOrDefault(wordMatcher.group(1), 0.0);
            if (wordMatcher.group(3) != null) {
                hours += 0.5;
            }
            if (hours > 0) {
                return clampDuration((int) Math.round(hours * 60.0));
            }
        }

        Matcher gioMatcher = DURATION_GIO_PATTERN.matcher(text);
        while (gioMatcher.find()) {
            String full = gioMatcher.group(0);
            boolean hasExplicitDurationCue = full.startsWith("thời gian làm việc")
                    || full.startsWith("làm việc")
                    || full.startsWith("trong vòng")
                    || full.startsWith("làm")
                    || full.startsWith("thuê")
                    || full.startsWith("trong")
                    || full.startsWith("khoảng")
                    || full.startsWith("tầm")
                    || full.startsWith("mất")
                    || full.startsWith("kéo dài")
                    || full.startsWith("thêm")
                    || full.startsWith("còn")
                    || full.startsWith("thành")
                    || full.startsWith("lên")
                    || full.startsWith("xuống")
                    || gioMatcher.group(3) != null;
            if (!hasExplicitDurationCue || isLikelyClockTimeContext(text, gioMatcher.start(), gioMatcher.end())) {
                continue;
            }
            double hours = Double.parseDouble(gioMatcher.group(1).replace(',', '.'));
            if (gioMatcher.group(2) != null) {
                hours += 0.5;
            }
            return clampDuration((int) Math.round(hours * 60.0));
        }

        Matcher minuteMatcher = DURATION_MINUTE_PATTERN.matcher(text);
        if (minuteMatcher.find()) {
            int mins = Integer.parseInt(minuteMatcher.group(1));
            if (mins >= 15) {
                return clampDuration(mins);
            }
        }
        return null;
    }

    private boolean isLikelyClockTimeContext(String text, int start, int end) {
        String before = text.substring(Math.max(0, start - 12), start);
        String after = text.substring(end, Math.min(text.length(), end + 16));
        if (after.matches("^\\s*(sáng|trưa|chiều|tối|đêm|mai|kia|nay|ngày|\\d{1,2}).*")) {
            return true;
        }
        return before.matches(".*(?:lúc|vào|từ|đến|tới|hồi)\\s*$");
    }

    private String extractWorkloadSummary(String text) {
        LinkedHashMap<String, String> found = new LinkedHashMap<>();
        Matcher roomMatcher = ROOM_COUNT_PATTERN.matcher(text);
        while (roomMatcher.find()) {
            String item = roomMatcher.group(0).trim();
            found.putIfAbsent(item, item);
        }
        Matcher areaMatcher = AREA_PATTERN.matcher(text);
        while (areaMatcher.find()) {
            String item = areaMatcher.group(0).trim();
            found.putIfAbsent(item, item);
        }
        for (String phrase : WORKLOAD_PHRASES) {
            if (text.contains(phrase) && !alreadyCovered(found, phrase)) {
                found.put(phrase, phrase);
            }
        }
        if (found.isEmpty()) {
            return null;
        }
        return String.join(", ", new ArrayList<>(found.values()));
    }

    private static boolean alreadyCovered(Map<String, String> existing, String phrase) {
        for (String key : existing.keySet()) {
            if (key.contains(phrase)) {
                return true;
            }
        }
        return false;
    }

    private static int parseCountToken(String token) {
        Double word = NUMBER_WORDS.get(token);
        if (word != null) {
            return Math.max(1, word.intValue());
        }
        try {
            return Math.max(1, Integer.parseInt(token));
        } catch (NumberFormatException ex) {
            return 1;
        }
    }

    private static int clampDuration(int minutes) {
        return Math.max(30, Math.min(720, minutes));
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
        while (matcher.find()) {
            String matched = matcher.group(0);
            int start = matcher.start();
            int end = matcher.end();
            String before = text.substring(Math.max(0, start - 26), start);
            String after = text.substring(end, Math.min(text.length(), end + 12));
            boolean isDurationGio = (before.matches(".*(?:thời gian làm việc(?:\\s+là)?|làm việc(?:\\s+là)?|trong vòng|làm|thuê|trong|khoảng|tầm|mất|kéo dài)\\s*$")
                    || after.matches("^\\s*(đồng hồ|liền).*"))
                    && !after.matches("^\\s*(sáng|trưa|chiều|tối|đêm|mai|kia|nay).*")
                    && !before.matches(".*(?:lúc|vào)\\s*$");
            if (isDurationGio && !matched.contains(":")) {
                continue;
            }

            int hour = Integer.parseInt(matcher.group(1));
            String minRaw = matcher.group(2);
            int minute = parseMinuteToken(minRaw);
            LocalDateTime result = resolveClockDateTime(date, now, hasDayKeyword, isAfternoonOrEvening, isNoon, hour, minute);
            return new TimeExtraction(result, true);
        }

        Matcher wordClockMatcher = WORD_HOUR_MINUTE_PATTERN.matcher(text);
        while (wordClockMatcher.find()) {
            int start = wordClockMatcher.start();
            int end = wordClockMatcher.end();
            String before = text.substring(Math.max(0, start - 26), start);
            String after = text.substring(end, Math.min(text.length(), end + 12));
            boolean isDurationGio = (before.matches(".*(?:thời gian làm việc(?:\\s+là)?|làm việc(?:\\s+là)?|trong vòng|làm|thuê|trong|khoảng|tầm|mất|kéo dài)\\s*$")
                    || after.matches("^\\s*(đồng hồ|liền).*"))
                    && !after.matches("^\\s*(sáng|trưa|chiều|tối|đêm|mai|kia|nay).*")
                    && !before.matches(".*(?:lúc|vào)\\s*$");
            if (isDurationGio) {
                continue;
            }
            int hour = parseCountToken(wordClockMatcher.group(1));
            int minute = parseMinuteToken(wordClockMatcher.group(2));
            LocalDateTime result = resolveClockDateTime(date, now, hasDayKeyword, isAfternoonOrEvening, isNoon, hour, minute);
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

    private static int parseMinuteToken(String minRaw) {
        if ("rưỡi".equals(minRaw)) {
            return 30;
        }
        if (minRaw != null && !minRaw.isBlank()) {
            return Math.min(59, Integer.parseInt(minRaw));
        }
        return 0;
    }

    private static LocalDateTime resolveClockDateTime(
            LocalDate date,
            LocalDateTime now,
            boolean hasDayKeyword,
            boolean isAfternoonOrEvening,
            boolean isNoon,
            int rawHour,
            int minute) {
        int hour = rawHour;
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
        return result;
    }

    private static String normalize(String utterance) {
        if (utterance == null) {
            return "";
        }
        return Normalizer.normalize(utterance, Normalizer.Form.NFC)
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .trim();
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
