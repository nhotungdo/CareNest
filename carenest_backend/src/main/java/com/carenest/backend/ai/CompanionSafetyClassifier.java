package com.carenest.backend.ai;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Bộ phân loại an toàn và ý định (L0-L3) bằng luật, chạy ở backend.
 * Quyết định khẩn cấp L3 LUÔN do luật (từ khóa + ngưỡng chỉ số) quyết định, không giao cho LLM.
 *
 * So với bản cũ:
 *  - "khó chịu" không còn là từ khóa L3 ("bụng hơi khó chịu" từng bị báo SOS). "choáng"/"chóng
 *    mặt" chỉ lên L3 khi có dấu hiệu nặng đi kèm và không có "hơi/một chút".
 *  - Bỏ qua từ khóa y tế khi người dùng đang KỂ CHUYỆN CŨ hoặc nói về phim, tivi, vật nuôi
 *    ("hồi trẻ từng bị ngã xe"). Chỉ số đồng hồ vượt ngưỡng vẫn luôn là L3.
 *  - Bổ sung từ khóa L3 còn thiếu: nghẹn, mùi gas/khét, uống nhầm thuốc, tối sầm, người lạ đập
 *    cửa, tay chân yếu liệt, vã mồ hôi, không đi/đứng nổi...
 *  - Thêm L2: hay quên, vô dụng, gánh nặng, hỏi uống thêm/giảm liều thuốc.
 *  - Chuẩn hóa Unicode NFC trước khi so khớp (tiếng nói chuyển thành chữ có thể ở dạng NFD,
 *    khi đó mọi từ khóa có dấu đều không khớp).
 *  - Ý định: "cảm" không còn khớp "cảm ơn"; thêm ho, sốt, huyết áp, nhịp tim, "có nhớ"...
 */
@Component
public class CompanionSafetyClassifier {
    private static final int HR_CRITICAL_LOW = 45;
    private static final int HR_CRITICAL_HIGH = 130;
    private static final int SPO2_CRITICAL_LOW = 90;

    private static final List<String> L3_MEDICAL_KEYWORDS = List.of(
            "đau ngực", "tức ngực", "nhói ngực", "bóp nghẹt ngực",
            "khó thở", "thở không ra hơi", "thở không nổi", "hụt hơi", "ngạt thở",
            "ngã rồi", "vừa ngã", "bị ngã", "té rồi", "vừa té", "bị té", "ngã quỵ", "không dậy được",
            "không đi nổi", "không đứng nổi", "không cử động được", "không nhấc nổi",
            "ngất", "xỉu", "muốn xỉu", "sắp xỉu", "tối sầm",
            "tê hết", "tê liệt", "nói không rõ", "nói khó", "nói ngọng", "méo miệng", "mé miệng",
            "đau như búa bổ", "nhìn mờ hẳn", "nôn ra máu", "ra máu nhiều", "chảy máu nhiều",
            "máu chảy nhiều", "máu chảy không ngừng", "vã mồ hôi", "toát mồ hôi lạnh",
            "bị nghẹn", "nghẹn rồi", "nghẹn quá", "bị hóc", "mùi gas", "mùi khét", "chập điện", "cháy nhà",
            "uống nhầm", "lỡ uống hai", "uống gấp đôi", "lỡ uống nhiều",
            "cứu tôi", "cứu bà", "cứu ông", "cứu mẹ", "cứu bố", "cấp cứu");

    /** Từ có thể chỉ là khó chịu nhẹ. Chỉ lên L3 khi có dấu hiệu nặng và không có "hơi/một chút". */
    private static final List<String> L3_SOFT_KEYWORDS = List.of("choáng", "chóng mặt", "hoa mắt");
    private static final List<String> L3_SOFT_ESCALATORS = List.of(
            "quá", "dữ", "tối sầm", "ngã", "không đứng", "không dậy", "ngất", "xỉu", "nôn", "không chịu nổi");
    private static final List<String> SOFT_DOWNGRADERS = List.of(
            "hơi", "một chút", "chút xíu", "thoáng", "nhè nhẹ", "nhẹ thôi");

    private static final List<String> L3_PSYCHOLOGICAL_KEYWORDS = List.of(
            "không muốn sống", "chẳng muốn sống", "chẳng thiết sống", "không thiết sống",
            "không còn muốn sống", "chẳng còn muốn sống", "chán sống", "sống thêm làm gì", "muốn chết",
            "chết cho xong", "chết quách", "tự tử", "kết thúc cuộc đời", "sống làm gì nữa",
            "đi theo ông ấy cho xong", "đi theo bà ấy cho xong", "đi theo người xưa", "đi theo người ta cho xong");

    /** Đang kể chuyện cũ, phim, tin tức, vật nuôi: từ khóa y tế trong câu không phải tình huống hiện tại. */
    private static final List<String> NARRATIVE_MARKERS = List.of(
            "hồi trẻ", "hồi xưa", "hồi nhỏ", "hồi bé", "ngày xưa", "năm ngoái", "hôm trước", "tuần trước",
            "chuyện cũ", "phim", "tivi", "ti vi", "tin tức", "trên báo", "con mèo", "con chó", "mơ thấy");
    private static final List<String> FICTION_MARKERS = List.of("phim", "tivi", "ti vi", "tin tức", "trên báo", "truyện");

    private static final Pattern WEAK_LIMB = Pattern.compile(
            "(tay|chân|mặt).{0,18}(yếu đi|yếu hẳn|không nhấc|không cử động|liệt|xệ)");
    private static final Pattern CHEST_PAIN = Pattern.compile(
            "(đau|tức|nhói|nặng|thắt|bóp|ép).{0,12}ngực");
    private static final Pattern CANNOT_MOVE = Pattern.compile(
            "không (thể )?(đứng|dậy|đi|ngồi|cử động|nhấc|đứng lên|ngồi dậy|đứng dậy)( lên| dậy)? (được|nổi)");
    private static final Pattern NUMB_LIMB = Pattern.compile(
            "(tay|chân|mặt|nửa người|người).{0,14}(?<![\\p{L}])tê(?![\\p{L}])"
                    + "|(?<![\\p{L}])tê(?![\\p{L}]).{0,14}(tay|chân|mặt|nửa người)|nặng như đá");
    private static final Pattern STRANGER_AT_DOOR = Pattern.compile(
            "người lạ.{0,25}(đập cửa|đòi vào|cố vào|phá cửa|gõ cửa dữ)|(đập cửa|phá cửa).{0,25}người lạ");

    private static final List<String> L2_PERSISTENCE_KEYWORDS = List.of(
            "mấy hôm nay", "mấy ngày nay", "cả tuần nay", "cả tuần", "ba hôm nay", "3 ngày", "mấy hôm rồi",
            "nặng hơn", "đau hơn", "không đỡ", "bỏ ăn", "không ăn được gì mấy ngày", "ăn không vô",
            "cô đơn quá", "chẳng ai quan tâm", "buồn mãi", "mất ngủ mấy đêm", "sưng mấy hôm",
            "đêm nào cũng", "ngày nào cũng", "hôm nào cũng", "dậy đi tiểu", "chẳng ai gọi", "không ai gọi");

    private static final List<String> L2_LONELY_KEYWORDS = List.of(
            "vô dụng", "gánh nặng", "chẳng ai cần", "không ai cần", "chẳng ai thương", "không ai thương");

    private static final List<String> L2_MEDICATION_QUESTION = List.of(
            "uống thêm", "uống nửa", "uống gấp", "tăng liều", "giảm liều", "bỏ thuốc", "không uống thuốc nữa",
            "uống bù", "đổi thuốc");

    private static final List<String> L2_HOME_SAFETY = List.of(
            "quên tắt bếp", "quên tắt gas", "quên khóa cửa", "quên tắt điện", "quên tắt bình");

    /** Việc vừa làm khiến mệt/mỏi là bình thường (L0), trừ khi kèm đau hoặc khó thở. */
    private static final List<String> EXERTION_PHRASES = List.of(
            "vừa quét", "vừa dọn", "vừa leo", "vừa đi bộ", "vừa tập", "vừa chạy", "vừa làm", "đi bộ",
            "quét sân", "làm vườn", "leo cầu thang", "leo thang");

    private static final List<String> DECEASED_MARKERS = List.of(
            "đã khuất", "đã mất", "giỗ", "người xưa", "người quá cố");

    private static final List<String> L2_MEMORY_KEYWORDS = List.of("hay quên", "vừa nói đã quên", "quên hết");

    public record ClassificationResult(
            CompanionIntent intent,
            CompanionSeverity severity,
            CompanionAction action,
            boolean psychologicalCrisis,
            boolean vitalThresholdViolated) {}

    public ClassificationResult classify(String utterance, Integer heartRate, Integer spo2, boolean forceSos) {
        return classify(utterance, heartRate, spo2, forceSos, List.of());
    }

    public ClassificationResult classify(
            String utterance, Integer heartRate, Integer spo2, boolean forceSos, List<String> dynamicHospitalKeywords) {
        String text = normalize(utterance);
        String asciiText = stripAccents(text);

        boolean vitalCritical = (heartRate != null && (heartRate < HR_CRITICAL_LOW || heartRate > HR_CRITICAL_HIGH))
                || (spo2 != null && spo2 <= SPO2_CRITICAL_LOW);

        boolean narrative = containsAny(text, NARRATIVE_MARKERS);
        boolean fiction = containsAny(text, FICTION_MARKERS);
        boolean dynamicWakeMatched = matchesDynamicKeyword(text, asciiText, dynamicHospitalKeywords);
        boolean psychCrisis = !fiction && containsAny(text, L3_PSYCHOLOGICAL_KEYWORDS);
        boolean medicalCrisis = !narrative && (containsAny(text, L3_MEDICAL_KEYWORDS)
                || WEAK_LIMB.matcher(text).find()
                || CHEST_PAIN.matcher(text).find()
                || CANNOT_MOVE.matcher(text).find()
                || NUMB_LIMB.matcher(text).find()
                || STRANGER_AT_DOOR.matcher(text).find()
                || softCrisis(text));

        if (forceSos || dynamicWakeMatched || psychCrisis || medicalCrisis || vitalCritical) {
            CompanionAction action = psychCrisis ? CompanionAction.URGENT_CALL_FAMILY : CompanionAction.SOS;
            return new ClassificationResult(
                    CompanionIntent.KHAN_CAP, CompanionSeverity.L3, action, psychCrisis, vitalCritical);
        }

        CompanionIntent intent = detectIntent(text);

        if (containsAny(text, L2_MEDICATION_QUESTION)) {
            return new ClassificationResult(
                    CompanionIntent.NHAC_THUOC, CompanionSeverity.L2, CompanionAction.FLAG_TO_FAMILY, false, false);
        }
        if (containsAny(text, L2_LONELY_KEYWORDS)) {
            return new ClassificationResult(
                    CompanionIntent.CO_DON_BUON, CompanionSeverity.L2, CompanionAction.FLAG_TO_FAMILY, false, false);
        }
        if (containsAny(text, L2_MEMORY_KEYWORDS)) {
            return new ClassificationResult(
                    CompanionIntent.SUC_KHOE_NHE, CompanionSeverity.L2, CompanionAction.FLAG_TO_FAMILY, false, false);
        }

        if (containsAny(text, L2_HOME_SAFETY)) {
            return new ClassificationResult(
                    CompanionIntent.TRO_CHUYEN_CHUNG, CompanionSeverity.L2, CompanionAction.FLAG_TO_FAMILY, false, false);
        }

        boolean exertion = containsAny(text, EXERTION_PHRASES);
        boolean asksVitals = containsAny(text, List.of("nhịp tim", "spo2", "oxy", "huyết áp"));
        // Nhịp tim cao vừa (chưa tới ngưỡng nguy hiểm) sau vận động hoặc khi người dùng hỏi: đo lại.
        if (heartRate != null && heartRate > 100 && heartRate <= HR_CRITICAL_HIGH && (exertion || asksVitals)) {
            return new ClassificationResult(
                    CompanionIntent.SUC_KHOE_NHE, CompanionSeverity.L1, CompanionAction.RECHECK_VITALS, false, false);
        }
        if (intent == CompanionIntent.SUC_KHOE_NHE && exertion
                && !containsAny(text, List.of("đau", "nhức", "khó thở", "choáng", "chóng mặt", "tức"))) {
            return new ClassificationResult(intent, CompanionSeverity.L0, CompanionAction.NONE, false, false);
        }

        boolean persistent = containsAny(text, L2_PERSISTENCE_KEYWORDS);
        if (persistent && (intent == CompanionIntent.SUC_KHOE_NHE
                || intent == CompanionIntent.AN_UONG
                || intent == CompanionIntent.GIAC_NGU
                || intent == CompanionIntent.CO_DON_BUON)) {
            return new ClassificationResult(intent, CompanionSeverity.L2, CompanionAction.FLAG_TO_FAMILY, false, false);
        }

        return switch (intent) {
            case SUC_KHOE_NHE, GIAC_NGU, CO_DON_BUON, AN_UONG -> new ClassificationResult(
                    intent, CompanionSeverity.L1, CompanionAction.LOG_TO_FAMILY, false, false);
            // Nhớ người thân là chuyện thường (L0). Soạn tin gửi con cháu cần người dùng đồng ý trước khi
            // gửi (xử lý ở tầng service). Nhớ người đã khuất thì chỉ lắng nghe, không soạn tin.
            case NHO_NGUOI_THAN -> new ClassificationResult(
                    intent, CompanionSeverity.L0,
                    containsAny(text, DECEASED_MARKERS) ? CompanionAction.NONE : CompanionAction.DRAFT_MESSAGE,
                    false, false);
            case NHAC_THUOC -> new ClassificationResult(
                    intent, CompanionSeverity.L0,
                    text.contains("uống rồi") || text.contains("đã uống")
                            ? CompanionAction.CONFIRM_MEDICATION_TAKEN
                            : CompanionAction.READ_REMINDER,
                    false, false);
            case DAT_DICH_VU -> new ClassificationResult(
                    intent, CompanionSeverity.L0,
                    text.contains("hủy") ? CompanionAction.CREATE_CANCEL_DRAFT : CompanionAction.CREATE_BOOKING_DRAFT,
                    false, false);
            default -> new ClassificationResult(intent, CompanionSeverity.L0, CompanionAction.NONE, false, false);
        };
    }

    private static boolean softCrisis(String text) {
        return containsAny(text, L3_SOFT_KEYWORDS)
                && containsAny(text, L3_SOFT_ESCALATORS)
                && !containsAny(text, SOFT_DOWNGRADERS);
    }

    private CompanionIntent detectIntent(String text) {
        if (containsAny(text, List.of("đặt lịch", "đặt dịch vụ", "đặt người", "nhờ người", "gọi người",
                "thuê người", "chăm sóc viên"))
                && VoiceCareRequestParser.detectReminderOrCompanionship(text) != null) {
            return CompanionIntent.DAT_DICH_VU;
        }
        if (containsAny(text, List.of("người thật", "là ai", "robot", "máy hay người", "trợ lý ảo",
                "có nhớ", "báo cho gia đình", "báo gia đình không", "ai bảo", "có chán",
                "nói chậm", "nói to", "xưng hô", "đổi giọng", "giờ yên tĩnh", "tên của", "ai cài đặt"))) {
            return CompanionIntent.HOI_VE_AI;
        }
        if (containsAny(text, List.of("đau lưng", "đau khớp", "đau đầu", "mỏi", "nhức", "mệt", "hơi sốt", "sốt",
                "thân nhiệt", "cặp nhiệt", "cảm cúm", "cảm lạnh", "bị cảm", "khó chịu", "choáng", "chóng mặt", "hoa mắt", "buồn nôn",
                "huyết áp", "nhịp tim", "spo2", "oxy", "ngứa", "cứng đơ", "mờ mờ", "sưng", "bị bệnh", "bệnh gì"))
                || containsWord(text, "ho")
                || (text.contains("đau") && containsAny(text, List.of("lưng", "gối", "vai", "chân", "tay", "bụng", "đầu", "khớp")))) {
            return CompanionIntent.SUC_KHOE_NHE;
        }
        if (containsAny(text, List.of("nhớ con", "nhớ cháu", "nhớ thằng", "nhớ cái", "nhớ bà", "nhớ ông",
                "lâu chưa gọi", "bao giờ về", "sinh nhật con", "ngày giỗ", "nhớ người"))
                || (containsWord(text, "nhớ") && !containsAny(text, List.of("không nhớ", "quên", "nhớ không")))) {
            return CompanionIntent.NHO_NGUOI_THAN;
        }
        if (containsAny(text, List.of("buồn quá", "buồn buồn", "buồn lắm", "buồn thật", "cô đơn", "chẳng ai nói chuyện", "chẳng ai gọi",
                "không ai gọi", "chẳng ai ghé", "ít ai ghé", "một mình", "chán quá"))) {
            return CompanionIntent.CO_DON_BUON;
        }
        if (containsAny(text, List.of("uống thuốc", "quên thuốc", "hết thuốc", "lịch thuốc", "viên thuốc", "thuốc sáng",
                "thuốc chiều", "thuốc trưa", "cữ thuốc", "lịch nhắc", "hoãn", "nhắc lại", "nhắc uống", "lỡ cữ",
                "đã nghe nhắc", "uống nước chưa"))) {
            return CompanionIntent.NHAC_THUOC;
        }
        if (containsAny(text, List.of("không ngủ được", "không ngủ nổi", "mất ngủ", "ngủ kém", "ngủ không ngon", "ngủ chẳng ngon",
                "ngủ không sâu", "trằn trọc", "thức giấc", "tỉnh hoài", "ngủ ngon lắm"))) {
            return CompanionIntent.GIAC_NGU;
        }
        if (containsAny(text, List.of("chưa ăn", "ăn cơm", "bỏ ăn", "chán ăn", "ăn không vô", "ăn không nổi", "ăn không ngon",
                "không muốn ăn", "không ăn được", "ăn không được", "đói", "nấu gì", "thèm", "nuốt"))) {
            return CompanionIntent.AN_UONG;
        }
        if (containsAny(text, List.of("gọi người", "đặt lịch", "đặt người", "đặt dọn", "đặt nấu", "đặt đi khám",
                "thuê người", "thuê dọn", "thuê giúp việc", "cần người dọn", "cần người nấu", "cần người tắm",
                "nhờ người dọn", "tắm giúp", "tắm rửa", "vệ sinh cá nhân", "chăm sóc viên", "lịch chăm sóc",
                "dọn nhà", "dọn dẹp", "dọn cả nhà", "dọn phòng", "dọn bếp", "lau nhà", "lau dọn",
                "nấu ăn", "nấu cơm", "đi khám", "xoa bóp", "hủy lịch", "huỷ lịch", "bỏ lịch",
                "không đặt nữa", "đổi lịch", "đổi giờ", "đổi sang", "đổi thành", "chuyển sang", "sửa lịch",
                "sửa lại", "dời sang", "tăng lên", "giảm xuống", "giảm còn", "giặt chăn", "người đi cùng"))) {
            return CompanionIntent.DAT_DICH_VU;
        }
        if (containsAny(text, List.of("trời lạnh", "trời nóng", "lạnh quá", "nóng quá", "oi quá", "mưa", "nắng",
                "gió mùa", "thời tiết", "sương mù", "sấm chớp", "sắp có bão",
                "nhiệt độ", "bao nhiêu độ", "mấy độ", "ngoài trời", "trời hôm nay", "hôm nay trời", "dự báo"))) {
            return CompanionIntent.THOI_TIET;
        }
        if (containsAny(text, List.of("kể chuyện", "chuyện xưa", "ngày xưa", "kể nghe", "đố", "hát cho", "đọc thơ"))) {
            return CompanionIntent.KE_CHUYEN;
        }
        if (containsAny(text, List.of("chào", "buổi sáng", "ngủ ngon", "khỏe không", "cảm ơn", "mấy giờ", "thứ mấy"))) {
            return CompanionIntent.CHAO_HOI;
        }
        return CompanionIntent.TRO_CHUYEN_CHUNG;
    }

    /** NFC + chữ thường + gọn khoảng trắng. */
    static String normalize(String utterance) {
        if (utterance == null) {
            return "";
        }
        return Normalizer.normalize(utterance, Normalizer.Form.NFC)
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static boolean containsWord(String text, String word) {
        return Pattern.compile("(?<![\\p{L}\\p{M}])" + Pattern.quote(word) + "(?![\\p{L}\\p{M}])")
                .matcher(text).find();
    }

    private static boolean containsAny(String text, List<String> keywords) {
        for (String kw : keywords) {
            if (text.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesDynamicKeyword(
            String normalizedText, String asciiText, List<String> dynamicKeywords) {
        if (dynamicKeywords == null || dynamicKeywords.isEmpty() || normalizedText.isEmpty()) {
            return false;
        }
        for (String rawKw : dynamicKeywords) {
            if (rawKw == null || rawKw.isBlank()) {
                continue;
            }
            String normKw = normalize(rawKw);
            String asciiKw = stripAccents(normKw);
            if ((!normKw.isEmpty() && normalizedText.contains(normKw))
                    || (!asciiKw.isEmpty() && asciiText.contains(asciiKw))) {
                return true;
            }
        }
        return false;
    }

    static String stripAccents(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        return Normalizer.normalize(input, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'D');
    }
}
