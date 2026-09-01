package com.matstar.location.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.location.domain.LocationSearchCandidate;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("카카오 위치 검색 클라이언트")
class KakaoLocalLocationClientTest {

    private static HttpServer server;
    private static final AtomicReference<String> lastRawQuery = new AtomicReference<>();

    @BeforeAll
    static void setUpServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v2/local/search/address.json", new AddressJsonHandler());
        server.createContext("/v2/local/search/keyword.json", new KeywordJsonHandler());
        server.start();
    }

    @AfterAll
    static void tearDownServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("주소 검색 API를 호출하고 행정구역 결과를 변환한다")
    void searchByAddressCallsKakaoAndMapsResponse() {
        // given
        KakaoLocalLocationClient client = new KakaoLocalLocationClient(new ObjectMapper());
        ReflectionTestUtils.setField(client, "restApiKey", "test-key");
        ReflectionTestUtils.setField(client, "baseUrl", "http://localhost:" + server.getAddress().getPort());

        // when
        List<LocationSearchCandidate> candidates = client.searchByAddress("대연동");

        // then
        assertThat(lastRawQuery.get()).contains("query=");
        assertThat(lastRawQuery.get()).contains("size=15");
        assertThat(candidates).hasSize(1);
        assertThat(candidates.get(0).type()).isEqualTo(com.matstar.location.domain.LocationSearchType.ADMINISTRATIVE_AREA);
        assertThat(candidates.get(0).name()).isEqualTo("대연동");
        assertThat(candidates.get(0).subtitle()).isEqualTo("부산광역시 남구");
        assertThat(candidates.get(0).latitude()).isEqualTo(35.1341);
        assertThat(candidates.get(0).longitude()).isEqualTo(129.1001);
    }

    @Test
    @DisplayName("키워드 검색 결과 중 지하철역만 변환한다")
    void searchSubwayStationsCallsKakaoAndFiltersStations() {
        // given
        KakaoLocalLocationClient client = new KakaoLocalLocationClient(new ObjectMapper());
        ReflectionTestUtils.setField(client, "restApiKey", "test-key");
        ReflectionTestUtils.setField(client, "baseUrl", "http://localhost:" + server.getAddress().getPort());

        // when
        List<LocationSearchCandidate> candidates = client.searchSubwayStations("서면역");

        // then
        assertThat(lastRawQuery.get()).contains("query=");
        assertThat(lastRawQuery.get()).contains("category_group_code=SW8");
        assertThat(candidates).singleElement()
                .extracting(LocationSearchCandidate::type, LocationSearchCandidate::name)
                .containsExactly(com.matstar.location.domain.LocationSearchType.SUBWAY_STATION, "서면역");
    }

    private static class AddressJsonHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            lastRawQuery.set(exchange.getRequestURI().getRawQuery());
            String responseBody = """
                    {
                      "documents": [
                        {
                          "address_name": "부산 남구 대연동",
                          "address_type": "REGION",
                          "address": {
                            "region_1depth_name": "부산광역시",
                            "region_2depth_name": "남구",
                            "region_3depth_name": "대연동",
                            "region_3depth_h_name": "대연동"
                          },
                          "x": "129.1001",
                          "y": "35.1341"
                        }
                      ]
                    }
                    """;
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json;charset=UTF-8");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        }
    }

    private static class KeywordJsonHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            lastRawQuery.set(exchange.getRequestURI().getRawQuery());
            String responseBody = """
                    {
                      "documents": [
                        {
                          "place_name": "서면역",
                          "category_group_code": "SW8",
                          "road_address_name": "부산 부산진구 중앙대로",
                          "address_name": "부산 부산진구 부전동",
                          "x": "129.0596",
                          "y": "35.1578"
                        },
                        {
                          "place_name": "서면 맛집",
                          "category_group_code": "FD6",
                          "x": "129.0600",
                          "y": "35.1580"
                        }
                      ]
                    }
                    """;
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json;charset=UTF-8");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        }
    }
}
