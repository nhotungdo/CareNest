package com.carenest.backend;

import com.carenest.backend.ai.CompanionIntent;
import com.carenest.backend.ai.CompanionSafetyClassifier;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.integration.weather.WeatherService;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WeatherServiceTest {

    @Test
    void weatherKeywordsClassifyAsThoiTietWhileBodyTempStaysHealth() {
        var classifier = new CompanionSafetyClassifier();

        assertThat(classifier.classify("Ngoài trời hôm nay bao nhiêu độ?", 75, 97, false).intent())
                .isEqualTo(CompanionIntent.THOI_TIET);
        assertThat(classifier.classify("Nhiệt độ ngoài trời bây giờ mấy độ rồi con?", 75, 97, false).intent())
                .isEqualTo(CompanionIntent.THOI_TIET);
        assertThat(classifier.classify("Hôm nay đo thân nhiệt thấy hơi sốt", 75, 97, false).intent())
                .isEqualTo(CompanionIntent.SUC_KHOE_NHE);
    }

    @Test
    void fetchesWeatherForElderHomeAddressAndCachesResponse() throws IOException {
        AtomicInteger forecastHits = new AtomicInteger(0);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/forecast", exchange -> {
            forecastHits.incrementAndGet();
            String query = exchange.getRequestURI().getQuery();
            byte[] body = ("""
                    {
                      "current": {
                        "time": "2026-12-17T09:30",
                        "temperature_2m": 13.7,
                        "apparent_temperature": 12.2,
                        "relative_humidity_2m": 82,
                        "weather_code": 51
                      },
                      "daily": {
                        "temperature_2m_min": [11.4],
                        "temperature_2m_max": [17.8]
                      }
                    }
                    """).getBytes(StandardCharsets.UTF_8);
            assertThat(query).contains("latitude=10.7769");
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.start();
        try {
            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
            WeatherService service = new WeatherService(baseUrl, baseUrl);
            Elder elder = new Elder();
            elder.setHomeAddress("120 Nguyễn Thị Minh Khai, TP. Hồ Chí Minh");

            Optional<WeatherService.WeatherSnapshot> first = service.getCurrentWeather(elder, "Ngoài trời bao nhiêu độ?");
            Optional<WeatherService.WeatherSnapshot> second = service.getCurrentWeather(elder, "Thời tiết thế nào?");

            assertThat(first).isPresent();
            assertThat(first.get().locationName()).isEqualTo("TP. Hồ Chí Minh");
            assertThat(first.get().temperatureC()).isEqualTo(14);
            assertThat(first.get().minTemperatureC()).isEqualTo(11);
            assertThat(first.get().maxTemperatureC()).isEqualTo(18);
            assertThat(first.get().conditionVi()).isEqualTo("có mưa phùn nhẹ");
            assertThat(first.get().toPromptBlock()).contains("14 độ C", "TP. Hồ Chí Minh");
            assertThat(first.get().formatFallbackReply("Bác", "Cháu")).contains("14 độ C", "TP. Hồ Chí Minh");
            assertThat(second).isPresent();
            assertThat(forecastHits.get()).isEqualTo(1);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void utteranceCityOverridesElderAddress() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/forecast", exchange -> {
            String query = exchange.getRequestURI().getQuery();
            assertThat(query).contains("latitude=21.0285");
            byte[] body = """
                    {"current":{"time":"2026-12-17T09:30","temperature_2m":14.0,"apparent_temperature":13.0,"relative_humidity_2m":80,"weather_code":3}}
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.start();
        try {
            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
            WeatherService service = new WeatherService(baseUrl, baseUrl);
            Elder elder = new Elder();
            elder.setHomeAddress("120 Nguyễn Thị Minh Khai, TP. Hồ Chí Minh");

            Optional<WeatherService.WeatherSnapshot> hanoi = service.getCurrentWeather(elder, "Ở Hà Nội hôm nay mấy độ?");
            assertThat(hanoi).isPresent();
            assertThat(hanoi.get().locationName()).isEqualTo("Hà Nội");
            assertThat(hanoi.get().temperatureC()).isEqualTo(14);
        } finally {
            server.stop(0);
        }
    }
}
