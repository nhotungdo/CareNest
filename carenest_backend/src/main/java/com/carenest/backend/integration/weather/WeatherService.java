package com.carenest.backend.integration.weather;

import com.carenest.backend.entity.Elder;
import com.fasterxml.jackson.databind.JsonNode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Tra cứu thời tiết thực tế theo địa chỉ người cao tuổi (hoặc địa danh trong câu hỏi) qua Open-Meteo
 * để AI không tự đoán sai nhiệt độ ngoài trời.
 */
@Service
@Slf4j
public class WeatherService {

    private static final Duration CACHE_TTL = Duration.ofMinutes(10);
    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern CITY_PREFIX = Pattern.compile(
            "(?i)\\b(?:thành phố|tp\\.?|tỉnh|quận|huyện|thị xã|phường|xã)\\s+");

    private record CityPoint(String displayName, double latitude, double longitude, List<String> aliases) {}

    private record CachedWeather(WeatherSnapshot snapshot, Instant fetchedAt) {
        boolean isExpired(Instant now) {
            return Duration.between(fetchedAt, now).compareTo(CACHE_TTL) > 0;
        }
    }

    public record WeatherSnapshot(
            String locationName,
            int temperatureC,
            int apparentTemperatureC,
            int humidityPercent,
            Integer minTemperatureC,
            Integer maxTemperatureC,
            String conditionVi,
            String observedTime) {

        /** Tạo khối dữ kiện thời tiết thực tế đưa vào system prompt gửi Gemini. */
        public String toPromptBlock() {
            StringBuilder sb = new StringBuilder("\n[THỜI TIẾT THỰC TẾ HIỆN TẠI]\n");
            sb.append("- Khu vực: ").append(locationName).append("\n");
            if (observedTime != null && !observedTime.isBlank()) {
                sb.append("- Thời điểm cập nhật: ").append(observedTime).append("\n");
            }
            sb.append("- Nhiệt độ ngoài trời hiện tại: ").append(temperatureC).append(" độ C")
                    .append(" (cảm giác như ").append(apparentTemperatureC).append(" độ C)\n");
            if (minTemperatureC != null && maxTemperatureC != null) {
                sb.append("- Dao động trong ngày: ").append(minTemperatureC)
                        .append(" đến ").append(maxTemperatureC).append(" độ C\n");
            }
            sb.append("- Trạng thái: ").append(conditionVi)
                    .append(", độ ẩm ").append(humidityPercent).append("%\n");
            sb.append("- QUY TẮC BẮT BUỘC: Khi trả lời về thời tiết hoặc nhiệt độ, phải nói đúng số liệu thực tế ở trên, tuyệt đối không bịa số khác.");
            return sb.toString();
        }

        /** Câu trả lời dự phòng dùng số liệu thật nếu Gemini tạm thời không phản hồi. */
        public String formatFallbackReply(String elderHonorific, String aiSelfPronoun) {
            String honorific = (elderHonorific == null || elderHonorific.isBlank()) ? "bác" : elderHonorific.trim();
            String pronoun = (aiSelfPronoun == null || aiSelfPronoun.isBlank()) ? "cháu" : aiSelfPronoun.trim();
            String rangePart = (minTemperatureC != null && maxTemperatureC != null)
                    ? " (trong ngày khoảng " + minTemperatureC + " đến " + maxTemperatureC + " độ)"
                    : "";
            return "Dạ, ngoài trời ở " + locationName + " hiện tại khoảng " + temperatureC
                    + " độ C, " + conditionVi + rangePart + ". "
                    + honorific + " nhớ giữ gìn sức khỏe và uống đủ nước nhé, "
                    + pronoun.toLowerCase(Locale.ROOT) + " luôn ở đây với " + honorific.toLowerCase(Locale.ROOT) + " ạ.";
        }
    }

    private static final CityPoint DEFAULT_CITY = new CityPoint(
            "Hà Nội", 21.0285, 105.8542, List.of("ha noi", "hanoi"));

    private static final List<CityPoint> KNOWN_CITIES = List.of(
            DEFAULT_CITY,
            new CityPoint("TP. Hồ Chí Minh", 10.7769, 106.7009,
                    List.of("ho chi minh", "tp hcm", "tphcm", "sai gon", "saigon")),
            new CityPoint("Đà Nẵng", 16.0544, 108.2022, List.of("da nang", "danang")),
            new CityPoint("Hải Phòng", 20.8449, 106.6881, List.of("hai phong", "haiphong")),
            new CityPoint("Cần Thơ", 10.0452, 105.7469, List.of("can tho", "cantho")),
            new CityPoint("Huế", 16.4637, 107.5909, List.of("thua thien hue", "tp hue", "hue")),
            new CityPoint("Đà Lạt", 11.9404, 108.4583, List.of("da lat", "dalat", "lam dong")),
            new CityPoint("Nha Trang", 12.2388, 109.1967, List.of("nha trang", "khanh hoa")),
            new CityPoint("Vũng Tàu", 10.3460, 107.0843, List.of("vung tau", "ba ria")),
            new CityPoint("Bắc Ninh", 21.1861, 106.0763, List.of("bac ninh")),
            new CityPoint("Hải Dương", 20.9373, 106.3146, List.of("hai duong")),
            new CityPoint("Quảng Ninh", 20.9517, 107.0748, List.of("quang ninh", "ha long")),
            new CityPoint("Thanh Hóa", 19.8067, 105.7852, List.of("thanh hoa")),
            new CityPoint("Nghệ An", 18.6796, 105.6813, List.of("nghe an", "tp vinh")),
            new CityPoint("Bình Dương", 10.9804, 106.6519, List.of("binh duong", "thu dau mot")),
            new CityPoint("Đồng Nai", 10.9465, 106.8427, List.of("dong nai", "bien hoa"))
    );

    private final RestClient forecastClient;
    private final RestClient geocodingClient;
    private final Map<String, CachedWeather> weatherCache = new ConcurrentHashMap<>();
    private final Map<String, CityPoint> geocodeCache = new ConcurrentHashMap<>();

    @Autowired
    public WeatherService() {
        this("https://api.open-meteo.com", "https://geocoding-api.open-meteo.com");
    }

    public WeatherService(String forecastBaseUrl, String geocodingBaseUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(4));

        this.forecastClient = RestClient.builder()
                .baseUrl(forecastBaseUrl)
                .requestFactory(factory)
                .build();
        this.geocodingClient = RestClient.builder()
                .baseUrl(geocodingBaseUrl)
                .requestFactory(factory)
                .build();
    }

    /** Lấy thời tiết hiện tại ưu tiên theo địa danh trong câu hỏi, sau đó theo địa chỉ của người cao tuổi. */
    public Optional<WeatherSnapshot> getCurrentWeather(Elder elder, String userUtterance) {
        CityPoint location = resolveLocation(elder, userUtterance);
        String cacheKey = String.format(Locale.ROOT, "%.3f,%.3f", location.latitude(), location.longitude());
        Instant now = Instant.now();

        CachedWeather cached = weatherCache.get(cacheKey);
        if (cached != null && !cached.isExpired(now)) {
            return Optional.of(cached.snapshot());
        }

        Optional<WeatherSnapshot> fetched = fetchOpenMeteo(location);
        fetched.ifPresent(snapshot -> weatherCache.put(cacheKey, new CachedWeather(snapshot, now)));
        return fetched;
    }

    CityPoint resolveLocation(Elder elder, String userUtterance) {
        Optional<CityPoint> fromUtterance = matchKnownCity(userUtterance);
        if (fromUtterance.isPresent()) {
            return fromUtterance.get();
        }
        String address = elder != null ? elder.getHomeAddress() : null;
        Optional<CityPoint> fromAddress = matchKnownCity(address);
        if (fromAddress.isPresent()) {
            return fromAddress.get();
        }
        if (address != null && !address.isBlank()) {
            Optional<CityPoint> geocoded = geocodeAddress(address);
            if (geocoded.isPresent()) {
                return geocoded.get();
            }
        }
        return DEFAULT_CITY;
    }

    private Optional<WeatherSnapshot> fetchOpenMeteo(CityPoint location) {
        try {
            JsonNode root = forecastClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/v1/forecast")
                            .queryParam("latitude", location.latitude())
                            .queryParam("longitude", location.longitude())
                            .queryParam("current", "temperature_2m,apparent_temperature,relative_humidity_2m,weather_code")
                            .queryParam("daily", "temperature_2m_max,temperature_2m_min")
                            .queryParam("timezone", "Asia/Ho_Chi_Minh")
                            .queryParam("forecast_days", 1)
                            .build())
                    .retrieve()
                    .body(JsonNode.class);
            if (root == null || root.path("current").isMissingNode()) {
                return Optional.empty();
            }
            JsonNode current = root.path("current");
            if (!current.has("temperature_2m")) {
                return Optional.empty();
            }
            int tempC = (int) Math.round(current.path("temperature_2m").asDouble());
            int apparentC = current.has("apparent_temperature")
                    ? (int) Math.round(current.path("apparent_temperature").asDouble())
                    : tempC;
            int humidity = current.path("relative_humidity_2m").asInt(75);
            int code = current.path("weather_code").asInt(-1);
            String observed = current.path("time").asText("");
            if (observed.contains("T")) {
                observed = observed.substring(observed.indexOf('T') + 1);
            }

            JsonNode daily = root.path("daily");
            Integer minC = firstRounded(daily.path("temperature_2m_min"));
            Integer maxC = firstRounded(daily.path("temperature_2m_max"));

            return Optional.of(new WeatherSnapshot(
                    location.displayName(),
                    tempC,
                    apparentC,
                    humidity,
                    minC,
                    maxC,
                    describeWmoCode(code),
                    observed));
        } catch (Exception ex) {
            log.warn("Không lấy được dữ liệu thời tiết Open-Meteo cho {}: {}", location.displayName(), ex.getMessage());
            return Optional.empty();
        }
    }

    private Optional<CityPoint> geocodeAddress(String address) {
        String candidate = extractCityCandidate(address);
        if (candidate.isBlank()) {
            return Optional.empty();
        }
        String cacheKey = normalizeAscii(candidate);
        CityPoint cached = geocodeCache.get(cacheKey);
        if (cached != null) {
            return Optional.of(cached);
        }
        try {
            String encodedQuery = URLEncoder.encode(candidate, StandardCharsets.UTF_8);
            JsonNode root = geocodingClient.get()
                    .uri("/v1/search?name=" + encodedQuery + "&count=1&language=vi&format=json")
                    .retrieve()
                    .body(JsonNode.class);
            JsonNode results = root == null ? null : root.path("results");
            if (results != null && results.isArray() && !results.isEmpty()) {
                JsonNode first = results.get(0);
                double lat = first.path("latitude").asDouble(Double.NaN);
                double lon = first.path("longitude").asDouble(Double.NaN);
                String name = first.path("name").asText(candidate).trim();
                if (!Double.isNaN(lat) && !Double.isNaN(lon)) {
                    CityPoint point = new CityPoint(name, lat, lon, List.of());
                    geocodeCache.put(cacheKey, point);
                    return Optional.of(point);
                }
            }
        } catch (Exception ex) {
            log.debug("Open-Meteo geocoding fallback skipped for '{}': {}", candidate, ex.getMessage());
        }
        return Optional.empty();
    }

    private static Optional<CityPoint> matchKnownCity(String rawText) {
        String normalized = normalizeAscii(rawText);
        if (normalized.isEmpty()) {
            return Optional.empty();
        }
        for (CityPoint city : KNOWN_CITIES) {
            for (String alias : city.aliases()) {
                if (normalized.contains(alias)) {
                    return Optional.of(city);
                }
            }
        }
        return Optional.empty();
    }

    private static String extractCityCandidate(String address) {
        String[] parts = address.split(",");
        String raw = parts[parts.length - 1].trim();
        return CITY_PREFIX.matcher(raw).replaceAll("").trim();
    }

    private static Integer firstRounded(JsonNode arr) {
        if (arr != null && arr.isArray() && !arr.isEmpty() && arr.get(0).isNumber()) {
            return (int) Math.round(arr.get(0).asDouble());
        }
        return null;
    }

    private static String normalizeAscii(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String decomposed = Normalizer.normalize(text.trim(), Normalizer.Form.NFD);
        String noMarks = DIACRITICS.matcher(decomposed).replaceAll("");
        return noMarks.replace('đ', 'd').replace('Đ', 'D')
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ")
                .trim();
    }

    static String describeWmoCode(int code) {
        return switch (code) {
            case 0 -> "trời quang đãng";
            case 1, 2 -> "trời ít mây";
            case 3 -> "trời nhiều mây";
            case 45, 48 -> "trời có sương mù";
            case 51, 53, 55, 56, 57 -> "có mưa phùn nhẹ";
            case 61, 63, 65, 66, 67 -> "trời có mưa";
            case 80, 81, 82 -> "có mưa rào";
            case 95, 96, 99 -> "có mưa dông";
            default -> "thời tiết ôn hòa";
        };
    }
}
