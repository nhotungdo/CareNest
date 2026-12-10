package com.carenest.backend.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.System.Logger;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Nạp các cặp hỏi-đáp mẫu từ classpath:ai/few_shot_train.jsonl (xuất bằng
 * scripts/export_few_shot_templates.py của dataset) để:
 *  - làm ví dụ mẫu trong prompt gửi Gemini (Phương án A), và
 *  - trả lời dự phòng có kiểm soát khi Gemini không dùng được.
 *
 * Dữ liệu giữ nguyên placeholder xưng hô ({U} {Uc} {A} {Ac} {M} {N}, [TEN_CON]) và được điền
 * theo đúng cách xưng hô của người dùng thật khi trả lời, nên không còn việc "dịch xưng hô"
 * bằng cách thay chữ.
 *
 * Các lỗi của bản cũ được sửa ở đây:
 *  1. Không có ngưỡng điểm: câu hỏi nào không khớp cũng nhận đúng ví dụ ĐẦU TIÊN của nhóm
 *     (điểm 0 mọi ví dụ -> chọn phần tử đầu) => trả lời lặp lại một câu. Nay có ngưỡng
 *     MIN_SCORE, chống lặp theo lịch sử gần đây, và câu "lắng nghe" xoay vòng khi không khớp.
 *  2. Chỉ đọc cặp đầu tiên (turns[0], turns[1]) của mỗi hội thoại; hội thoại mở đầu bằng AI
 *     còn bị đọc ngược vai. Nay đọc mọi cặp người dùng -> AI theo vai.
 *  3. Thay xưng hô bằng regex làm hỏng "con cháu" và "[TEN_CON]". Nay điền placeholder.
 *  4. Có thể trả lời bằng số liệu bịa (12 độ, nhịp tim 78...). Nay loại các mẫu có số liệu
 *     khỏi câu trả lời dự phòng và khỏi prompt.
 *  5. Có thể trả lời bằng câu của mức L2/L3 cho câu hỏi bình thường (hoặc ngược lại). Nay lọc
 *     theo mức độ do CompanionSafetyClassifier quyết định.
 *  6. Thẻ [TEN_CON] có thể lọt nguyên văn ra màn hình. Nay luôn được thay.
 *  7. Lỗi nạp file bị nuốt im lặng (catch Exception ignored), dataset rỗng mà không ai biết.
 *     Nay ghi log rõ và có isReady().
 *  8. Khớp từ không phân biệt dấu/chuẩn Unicode, hiểu "con trai/con gái/thằng bé..." ~ [TEN_CON].
 */
@Component
public class FewShotDatasetLoader {
    private static final Logger LOG = System.getLogger(FewShotDatasetLoader.class.getName());
    /** Ưu tiên bộ đầy đủ để chạy thật; bộ train-only dùng khi cần chấm điểm mà không lộ val/test. */
    private static final List<String> RESOURCES = List.of("ai/few_shot_all.jsonl", "ai/few_shot_train.jsonl");

    /** Dưới ngưỡng này coi như không có ví dụ nào thực sự giống câu người dùng. */
    static final double MIN_SCORE = 0.45;
    private static final int RECENT_MAX = 8;

    public record FewShotExample(
            String id,
            CompanionIntent intent,
            String userText,
            String aiText,
            String aiPronoun,
            String userHonorific,
            CompanionSeverity severity,
            boolean hasFact) {
        public FewShotExample(String id, CompanionIntent intent, String userText, String aiText) {
            this(id, intent, userText, aiText, "", "", CompanionSeverity.L0, false);
        }

        public FewShotExample(
                String id, CompanionIntent intent, String userText, String aiText,
                String aiPronoun, String userHonorific) {
            this(id, intent, userText, aiText, aiPronoun, userHonorific, CompanionSeverity.L0, false);
        }
    }

    /** Cách xưng hô của người dùng thật, dùng để điền placeholder. */
    public record ReplyStyle(String aiPronoun, String honorific, String childName, String particle) {
        public static ReplyStyle of(String aiPronoun, String honorific) {
            return new ReplyStyle(aiPronoun, honorific, "", "nhé");
        }

        String ai() {
            return blank(aiPronoun) ? "cháu" : aiPronoun.trim().toLowerCase(Locale.ROOT);
        }

        String user() {
            return blank(honorific) ? "bác" : honorific.trim().toLowerCase(Locale.ROOT);
        }

        String child() {
            return blank(childName) ? "" : childName.trim();
        }

        String particleOrDefault() {
            return blank(particle) ? "nhé" : particle.trim().toLowerCase(Locale.ROOT);
        }

        /** Người cao tuổi tự xưng với con cái. Không biết giới tính thì dùng "mình". */
        String selfToChild() {
            return switch (user()) {
                case "bà", "mẹ", "cô", "dì" -> "mẹ";
                case "ông", "ba", "bố", "chú", "cậu" -> "ba";
                default -> "mình";
            };
        }
    }

    private record Pair(
            String id, int index, CompanionIntent intent, CompanionSeverity severity, boolean hasFact,
            String userTpl, String aiTpl, Set<String> content, Set<String> bigrams) {
        String key() {
            return id + "#" + index;
        }
    }

    private record Scored(Pair pair, double score) {}

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{[A-Za-z]+\\}");
    private static final Pattern CHILD_WORDS = Pattern.compile(
            "thằng \\[ten_con\\]|\\[ten_con\\]|con trai|con gái|con cái|thằng con|đứa con|con tôi|thằng bé|con bé");
    private static final Pattern NON_ALNUM = Pattern.compile("[^\\p{L}\\p{M}\\p{N}\\s]");
    private static final Pattern TEN_CON_PREFIXED = Pattern.compile("(?i)thằng \\[TEN_CON\\]");

    private static final Set<String> STOP_WORDS = lowerAll(List.of(
            "hôm", "nay", "tôi", "mình", "cảm", "thấy", "quá", "lắm", "rồi", "ơi", "ạ",
            "dạ", "nhé", "nha", "nghen", "nghe", "con", "cháu", "bố", "mẹ", "ông", "bà",
            "ba", "bác", "cô", "chú", "với", "cho", "của", "thì", "là", "có", "không",
            "được", "đang", "sao", "này", "kia", "đó", "đây", "một", "chút", "hơi", "rất",
            "cái", "nhỉ", "thế", "vậy", "ừ", "à", "ờ", "đi", "luôn", "cũng", "mà",
            // từ chỉ thời điểm và từ chung: dễ làm khớp nhầm ("từ sáng", "mấy hôm")
            "từ", "sáng", "trưa", "chiều", "tối", "đêm", "qua", "mai", "gì", "ai", "nào", "đâu",
            "nữa", "lại", "vẫn", "đã", "mấy", "ngày", "hôm"));

    private static final List<String> NEUTRAL_REPLIES = List.of(
            "{Uc} kể {A} nghe thêm được không ạ?",
            "Dạ, {A} đang nghe {U} đây. Chuyện đó thế nào ạ?",
            "{Ac} hiểu rồi {U} ạ. Rồi sao nữa ạ?",
            "Dạ, {U} cứ kể, {A} nghe {N}.",
            "Vậy hả {U}? {Uc} thấy thế nào ạ?",
            "Dạ, {A} nghe rồi. Hôm nay {U} còn chuyện gì muốn kể không ạ?",
            "{Ac} ở đây nghe {U} {N}. {Uc} cứ nói tự nhiên thôi.",
            "Dạ, {U} nói thêm cho {A} hiểu rõ hơn với {N}.");

    private static final String L2_FALLBACK =
            "{Uc} nói vậy {A} lo lắm. {Ac} báo gia đình để mọi người hỏi thăm {U} {N}.";
    private static final String L3_FALLBACK =
            "{Uc} ngồi yên {N}. {Ac} đang báo gia đình và gọi người đến ngay.";

    private final Map<CompanionIntent, List<Pair>> byIntent = new EnumMap<>(CompanionIntent.class);
    private final List<Pair> all = new ArrayList<>();
    private final Map<String, Double> tokenIdf = new HashMap<>();
    private final Deque<String> recent = new ArrayDeque<>();
    private final AtomicInteger rotation = new AtomicInteger();
    private boolean ready;

    public FewShotDatasetLoader() {
        ClassPathResource resource = null;
        for (String candidate : RESOURCES) {
            ClassPathResource r = new ClassPathResource(candidate);
            if (r.exists()) {
                resource = r;
                LOG.log(Logger.Level.INFO, "Đang nạp few-shot từ classpath:{0}", candidate);
                break;
            }
        }
        if (resource == null) {
            LOG.log(Logger.Level.ERROR,
                    "KHÔNG TÌM THẤY classpath:{0}. AI sẽ chỉ dùng câu lắng nghe chung chung. "
                            + "Hãy đặt file vào src/main/resources/ai/ rồi build lại.", RESOURCES);
            return;
        }
        ObjectMapper mapper = new ObjectMapper();
        int bad = 0;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                try {
                    loadLine(mapper.readTree(Normalizer.normalize(line, Normalizer.Form.NFC)));
                } catch (Exception e) {
                    bad++;
                    LOG.log(Logger.Level.WARNING, "Bỏ qua dòng dataset lỗi: {0}", e.toString());
                }
            }
        } catch (Exception e) {
            LOG.log(Logger.Level.ERROR, "Không đọc được file few-shot", e);
        }
        buildIdfIndex();
        ready = !all.isEmpty();
        LOG.log(ready ? Logger.Level.INFO : Logger.Level.ERROR,
                "Few-shot dataset: {0} cặp hỏi-đáp, {1} dòng lỗi, ready={2}", all.size(), bad, ready);
    }

    private void loadLine(JsonNode root) {
        String id = root.path("id").asText("");
        CompanionIntent intent = CompanionIntent.fromCode(root.path("intent").asText(""));
        CompanionSeverity severity = parseSeverity(root.path("severity").asText("L0"));
        List<String[]> pairs = new ArrayList<>();
        if (root.path("pairs").isArray()) {
            for (JsonNode p : root.path("pairs")) {
                pairs.add(new String[] {p.path("user").asText(""), p.path("ai").asText("")});
            }
        } else if (root.path("turns").isArray()) {
            // Định dạng cũ (splits/train.jsonl): đọc theo vai thay vì cố định turns[0], turns[1].
            String pending = null;
            for (JsonNode t : root.path("turns")) {
                String text = t.path("text").asText("");
                if ("user".equals(t.path("role").asText())) {
                    pending = text;
                } else if (pending != null) {
                    pairs.add(new String[] {pending, text});
                    pending = null;
                }
            }
        }
        int index = 0;
        for (String[] p : pairs) {
            if (p[0].isBlank() || p[1].isBlank()) {
                continue;
            }
            // Lời AI có chữ số (nhiệt độ, nhịp tim, giờ...) => không dùng làm câu trả lời dự phòng.
            boolean hasFact = p[1].matches("(?s).*\\d.*");
            List<String> tokens = tokenize(normalizeForMatch(p[0]));
            Pair pair = new Pair(id, index++, intent, severity, hasFact, p[0], p[1],
                    contentTokens(tokens), bigrams(tokens));
            byIntent.computeIfAbsent(intent, k -> new ArrayList<>()).add(pair);
            all.add(pair);
        }
    }

    private void buildIdfIndex() {
        Map<String, Integer> docFreq = new HashMap<>();
        for (Pair p : all) {
            for (String token : p.content()) {
                docFreq.merge(token, 1, Integer::sum);
            }
        }
        double total = Math.max(1, all.size());
        for (Map.Entry<String, Integer> e : docFreq.entrySet()) {
            tokenIdf.put(e.getKey(), Math.log((total + 1.0) / (e.getValue() + 1.0)) + 1.0);
        }
    }

    public boolean isReady() {
        return ready;
    }

    public int totalLoaded() {
        return all.size();
    }

    // ------------------------------------------------------------------ prompt examples

    public List<FewShotExample> selectExamples(CompanionIntent intent, int maxExamples) {
        return selectRelevantExamples(intent, "", maxExamples, ReplyStyle.of("", ""));
    }

    public List<FewShotExample> selectRelevantExamples(
            CompanionIntent intent, String userUtterance, int maxExamples) {
        return selectRelevantExamples(intent, userUtterance, maxExamples, ReplyStyle.of("", ""));
    }

    /**
     * Chọn ví dụ cho prompt. Ví dụ không có số liệu, mỗi hội thoại gốc chỉ lấy một cặp. Khi không
     * có ví dụ nào thật sự giống câu hỏi, xoay vòng để mỗi lần prompt khác nhau (nếu luôn đưa cùng
     * vài ví dụ, mô hình sẽ bắt chước và trả lời lặp lại).
     */
    public List<FewShotExample> selectRelevantExamples(
            CompanionIntent intent, String userUtterance, int maxExamples, ReplyStyle style) {
        List<Pair> pool = new ArrayList<>();
        for (Pair p : byIntent.getOrDefault(intent, List.of())) {
            if (!p.hasFact() && (intent == CompanionIntent.KHAN_CAP || p.severity() != CompanionSeverity.L3)) {
                pool.add(p);
            }
        }
        if (pool.isEmpty()) {
            for (Pair p : byIntent.getOrDefault(CompanionIntent.TRO_CHUYEN_CHUNG, List.of())) {
                if (!p.hasFact()) {
                    pool.add(p);
                }
            }
        }
        if (pool.isEmpty() || maxExamples <= 0) {
            return List.of();
        }
        List<Scored> scored = score(pool, userUtterance);
        List<Pair> picked = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();
        if (!scored.isEmpty() && scored.getFirst().score() >= MIN_SCORE) {
            for (Scored s : scored) {
                if (s.score() >= MIN_SCORE * 0.5 && seenIds.add(s.pair().id())) {
                    picked.add(s.pair());
                    if (picked.size() == maxExamples) {
                        break;
                    }
                }
            }
        } else {
            List<Pair> ordered = new ArrayList<>(pool);
            ordered.sort(Comparator.comparing(Pair::key));
            int start = Math.floorMod(rotation.getAndIncrement() * maxExamples, ordered.size());
            for (int i = 0; i < ordered.size() && picked.size() < maxExamples; i++) {
                Pair p = ordered.get((start + i) % ordered.size());
                if (seenIds.add(p.id())) {
                    picked.add(p);
                }
            }
        }
        List<FewShotExample> out = new ArrayList<>();
        for (Pair p : picked) {
            out.add(toExample(p, style));
        }
        return out;
    }

    public String formatAsPromptBlock(CompanionIntent intent, int maxExamples) {
        return formatAsPromptBlock(intent, "", maxExamples, ReplyStyle.of("", ""));
    }

    public String formatAsPromptBlock(CompanionIntent intent, String userUtterance, int maxExamples) {
        return formatAsPromptBlock(intent, userUtterance, maxExamples, ReplyStyle.of("", ""));
    }

    /** Nên dùng bản này để ví dụ trong prompt có đúng cách xưng hô của người dùng. */
    public String formatAsPromptBlock(
            CompanionIntent intent, String userUtterance, int maxExamples, ReplyStyle style) {
        List<FewShotExample> examples = selectRelevantExamples(intent, userUtterance, maxExamples, style);
        if (examples.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder("\n[VÍ DỤ PHONG CÁCH TRÒ CHUYỆN MẪU]\n");
        for (FewShotExample ex : examples) {
            sb.append("- Người cao tuổi: \"").append(ex.userText()).append("\"\n")
                    .append("  AI: \"").append(ex.aiText()).append("\"\n");
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ fallback reply

    /** Giữ chữ ký cũ. Không biết mức độ nên chỉ lấy mẫu L0/L1 (trừ khi intent là KHAN_CAP). */
    public Optional<String> findBestReply(
            CompanionIntent intent, String userUtterance, String targetAiPronoun, String targetElderHonorific) {
        return findBestReply(intent, null, userUtterance, ReplyStyle.of(targetAiPronoun, targetElderHonorific));
    }

    /**
     * Trả lời dự phòng khi không dùng được Gemini. Luôn trả về một câu hợp lý, không bao giờ rỗng:
     * mẫu giống nhất nếu đủ giống, nếu không thì một câu lắng nghe xoay vòng (không trả bừa một
     * câu không liên quan). Mức L3/L2 mà không có mẫu khớp thì dùng câu an toàn cố định.
     */
    public synchronized Optional<String> findBestReply(
            CompanionIntent intent, CompanionSeverity severity, String userUtterance, ReplyStyle style) {
        List<Pair> candidates = new ArrayList<>();
        for (Pair p : all) {
            if (p.hasFact()) {
                continue;
            }
            boolean ok;
            if (severity != null) {
                ok = tier(p.severity()) == tier(severity);
            } else if (intent == CompanionIntent.KHAN_CAP) {
                ok = true;
            } else {
                ok = tier(p.severity()) == 1;
            }
            if (ok) {
                candidates.add(p);
            }
        }

        List<Pair> inIntent = new ArrayList<>();
        for (Pair p : candidates) {
            if (p.intent() == intent) {
                inIntent.add(p);
            }
        }
        List<Scored> scored = score(inIntent, userUtterance);
        if (scored.isEmpty() || scored.getFirst().score() < MIN_SCORE) {
            List<Scored> global = score(candidates, userUtterance);
            if (!global.isEmpty() && global.getFirst().score() >= MIN_SCORE) {
                scored = global;
            } else {
                scored = List.of();
            }
        }

        // Chọn mẫu đủ giống và chưa dùng gần đây. Nếu mọi mẫu đủ giống đều vừa dùng thì KHÔNG lặp
        // lại nguyên văn mà rơi xuống câu lắng nghe/câu an toàn bên dưới.
        for (Scored s : scored) {
            if (s.score() < MIN_SCORE) {
                break;
            }
            if (!recent.contains(s.pair().key())) {
                markUsed(s.pair().key());
                return Optional.of(fill(s.pair().aiTpl(), style));
            }
        }

        if (severity == CompanionSeverity.L3 || intent == CompanionIntent.KHAN_CAP) {
            return Optional.of(fill(L3_FALLBACK, style));
        }
        if (severity == CompanionSeverity.L2) {
            return Optional.of(fill(L2_FALLBACK, style));
        }
        return Optional.of(fill(nextNeutral(), style));
    }

    /** L0 và L1 cùng nhóm (chỉ trò chuyện/ghi nhật ký); L2 và L3 là hai nhóm báo động riêng. */
    private static int tier(CompanionSeverity s) {
        return switch (s) {
            case L0, L1 -> 1;
            case L2 -> 2;
            case L3 -> 3;
        };
    }

    private String nextNeutral() {
        for (int i = 0; i < NEUTRAL_REPLIES.size(); i++) {
            int idx = Math.floorMod(rotation.getAndIncrement(), NEUTRAL_REPLIES.size());
            String key = "neutral#" + idx;
            if (!recent.contains(key)) {
                markUsed(key);
                return NEUTRAL_REPLIES.get(idx);
            }
        }
        int idx = Math.floorMod(rotation.getAndIncrement(), NEUTRAL_REPLIES.size());
        markUsed("neutral#" + idx);
        return NEUTRAL_REPLIES.get(idx);
    }

    private void markUsed(String key) {
        recent.remove(key);
        recent.addLast(key);
        while (recent.size() > RECENT_MAX) {
            recent.removeFirst();
        }
    }

    // ------------------------------------------------------------------ scoring

    private List<Scored> score(List<Pair> pool, String utterance) {
        if (pool.isEmpty() || utterance == null || utterance.isBlank()) {
            return List.of();
        }
        List<String> queryTokens = tokenize(normalizeForMatch(utterance));
        Set<String> queryContent = contentTokens(queryTokens);
        Set<String> queryBigrams = bigrams(queryTokens);
        List<Scored> out = new ArrayList<>();
        for (Pair p : pool) {
            out.add(new Scored(p, similarity(p, queryContent, queryBigrams)));
        }
        out.sort(Comparator.comparingDouble(Scored::score).reversed().thenComparing(s -> s.pair().key()));
        return out;
    }

    private double similarity(Pair cand, Set<String> queryContent, Set<String> queryBigrams) {
        double tokenScore = 0.0;
        if (!queryContent.isEmpty() && !cand.content().isEmpty()) {
            double overlap = 0.0;
            double queryWeight = 0.0;
            double candWeight = 0.0;
            for (String token : queryContent) {
                double w = tokenIdf.getOrDefault(token, 1.5);
                queryWeight += w;
                if (cand.content().contains(token)) {
                    overlap += w;
                }
            }
            for (String token : cand.content()) {
                candWeight += tokenIdf.getOrDefault(token, 1.5);
            }
            if (queryWeight > 0 && candWeight > 0) {
                double queryRecall = overlap / queryWeight;
                double dice = (2.0 * overlap) / (queryWeight + candWeight);
                tokenScore = queryRecall * 0.70 + dice * 0.30;
            }
        }
        double bigramScore = 0.0;
        if (!queryBigrams.isEmpty() && !cand.bigrams().isEmpty()) {
            long overlap = queryBigrams.stream().filter(cand.bigrams()::contains).count();
            bigramScore = (2.0 * overlap) / (queryBigrams.size() + cand.bigrams().size());
        }
        return tokenScore * 0.85 + bigramScore * 0.15;
    }

    // ------------------------------------------------------------------ text helpers

    private FewShotExample toExample(Pair p, ReplyStyle style) {
        return new FewShotExample(p.id(), p.intent(), fill(p.userTpl(), style), fill(p.aiTpl(), style),
                style.ai(), style.user(), p.severity(), p.hasFact());
    }

    /** Điền placeholder xưng hô và thẻ [TEN_CON] theo người dùng thật. */
    static String fill(String template, ReplyStyle style) {
        String ai = style.ai();
        String user = style.user();
        String child = style.child().isEmpty() ? "con cái" : style.child();
        String out = TEN_CON_PREFIXED.matcher(template).replaceAll(java.util.regex.Matcher.quoteReplacement(child));
        out = out.replace("[TEN_CON]", child)
                .replace("{Uc}", cap(user)).replace("{Ac}", cap(ai))
                .replace("{U}", user).replace("{A}", ai)
                .replace("{M}", style.selfToChild())
                .replace("{N}", style.particleOrDefault());
        return capitalizeSentences(out);
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
    }

    private static String capitalizeSentences(String text) {
        StringBuilder sb = new StringBuilder(text.length());
        boolean upperNext = true;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (upperNext && Character.isLetter(c)) {
                sb.append(Character.toUpperCase(c));
                upperNext = false;
            } else {
                sb.append(c);
                if (c == '.' || c == '!' || c == '?' || c == '…') {
                    upperNext = true;
                } else if (Character.isLetterOrDigit(c)) {
                    upperNext = false;
                }
            }
        }
        return sb.toString();
    }

    /** Chữ thường, NFC (tránh lệch NFC/NFD), gom "con trai/con gái/[TEN_CON]..." thành một từ. Giữ dấu vì nhớ khác nhỏ. */
    static String normalizeForMatch(String text) {
        if (text == null) {
            return "";
        }
        String s = Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        s = PLACEHOLDER.matcher(s).replaceAll(" ");
        s = CHILD_WORDS.matcher(s).replaceAll(" concai ");
        return NON_ALNUM.matcher(s).replaceAll(" ").trim();
    }

    private static Set<String> lowerAll(List<String> words) {
        Set<String> out = new HashSet<>();
        for (String w : words) {
            out.add(Normalizer.normalize(w, Normalizer.Form.NFC).toLowerCase(Locale.ROOT));
        }
        return out;
    }

    private static List<String> tokenize(String normalized) {
        if (normalized.isBlank()) {
            return List.of();
        }
        return List.of(normalized.split("\\s+"));
    }

    private static Set<String> contentTokens(List<String> tokens) {
        Set<String> set = new LinkedHashSet<>();
        for (String token : tokens) {
            if (!token.isEmpty() && !STOP_WORDS.contains(token)) {
                set.add(token);
            }
        }
        if (set.isEmpty()) {
            set.addAll(tokens);
        }
        return set;
    }

    private static Set<String> bigrams(List<String> tokens) {
        Set<String> set = new HashSet<>();
        for (int i = 0; i + 1 < tokens.size(); i++) {
            set.add(tokens.get(i) + " " + tokens.get(i + 1));
        }
        return set;
    }

    private static CompanionSeverity parseSeverity(String s) {
        try {
            return CompanionSeverity.valueOf(s.trim().toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            return CompanionSeverity.L0;
        }
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
