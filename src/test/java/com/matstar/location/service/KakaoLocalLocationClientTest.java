package com.matstar.location.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.location.domain.LocationSearchCandidate;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("카카오 로컬 위치 클라이언트")
class KakaoLocalLocationClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("키워드 검색은 정확도 정렬로 위치를 반환한다")
    void searchByKeywordReturnsLocations() throws IOException {
        // given
        AtomicReference<String> requestedQuery = new AtomicReference<>();
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v2/local/search/keyword.json", exchange -> {
            requestedQuery.set(exchange.getRequestURI().getRawQuery());
            respond(
                    exchange,
                    200,
                    """
                            {
                              "documents": [
                                {
                                  "place_name": "부산 남구청",
                                  "category_name": "공공기관 > 행정기관 > 구청",
                                  "road_address_name": "부산 남구 못골로 19",
                                  "address_name": "부산 남구 대연동 1000-1",
                                  "x": "129.0911",
                                  "y": "35.1369"
                                }
                              ]
                            }
                            """
            );
        });
        server.start();

        KakaoLocalLocationClient client = new KakaoLocalLocationClient(objectMapper);
        ReflectionTestUtils.setField(client, "restApiKey", "test-rest-api-key");
        ReflectionTestUtils.setField(client, "baseUrl", "http://localhost:" + server.getAddress().getPort());

        // when
        List<LocationSearchCandidate> locations = client.searchByKeyword("부산 남구청", 10);

        // then
        assertThat(requestedQuery.get()).contains("query=%EB%B6%80%EC%82%B0+%EB%82%A8%EA%B5%AC%EC%B2%AD");
        assertThat(requestedQuery.get()).contains("sort=accuracy");
        assertThat(requestedQuery.get()).contains("size=10");
        assertThat(locations).hasSize(1);
        assertThat(locations.get(0).name()).isEqualTo("부산 남구청");
        assertThat(locations.get(0).address()).isEqualTo("부산 남구 못골로 19");
    }

    @Test
    @DisplayName("주소 검색은 주소와 좌표를 반환한다")
    void searchByAddressReturnsLocations() throws IOException {
        // given
        AtomicReference<String> requestedQuery = new AtomicReference<>();
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v2/local/search/address.json", exchange -> {
            requestedQuery.set(exchange.getRequestURI().getRawQuery());
            respond(
                    exchange,
                    200,
                    """
                            {
                              "documents": [
                                {
                                  "address_name": "부산 남구 대연동 123-4",
                                  "address_type": "REGION_ADDR",
                                  "road_address": {
                                    "address_name": "부산 남구 용소로 34번길 17"
                                  },
                                  "x": "129.1001",
                                  "y": "35.1341"
                                }
                              ]
                            }
                            """
            );
        });
        server.start();

        KakaoLocalLocationClient client = new KakaoLocalLocationClient(objectMapper);
        ReflectionTestUtils.setField(client, "restApiKey", "test-rest-api-key");
        ReflectionTestUtils.setField(client, "baseUrl", "http://localhost:" + server.getAddress().getPort());

        // when
        List<LocationSearchCandidate> locations = client.searchByAddress("부산 남구 대연동 123-4", 10);

        // then
        assertThat(requestedQuery.get()).contains("query=%EB%B6%80%EC%82%B0+%EB%82%A8%EA%B5%AC+%EB%8C%80%EC%97%B0%EB%8F%99+123-4");
        assertThat(requestedQuery.get()).contains("analyze_type=similar");
        assertThat(requestedQuery.get()).contains("size=10");
        assertThat(locations).hasSize(1);
        assertThat(locations.get(0).name()).isEqualTo("부산 남구 대연동 123-4");
        assertThat(locations.get(0).address()).isEqualTo("부산 남구 용소로 34번길 17");
    }

    private static void respond(HttpExchange exchange, int statusCode, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream outputStream = exchange.getResponseBody()) {
            outputStream.write(bytes);
        } finally {
            exchange.close();
        }
    }
}
