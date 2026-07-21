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
        server.createContext("/v2/local/search/address.json", new JsonHandler());
        server.start();
    }

    @AfterAll
    static void tearDownServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("주소 검색 API를 호출하고 좌표를 변환한다")
    void searchByAddressCallsKakaoAndMapsResponse() {
        // given
        KakaoLocalLocationClient client = new KakaoLocalLocationClient(new ObjectMapper());
        ReflectionTestUtils.setField(client, "restApiKey", "test-key");
        ReflectionTestUtils.setField(client, "baseUrl", "http://localhost:" + server.getAddress().getPort());

        // when
        List<LocationSearchCandidate> candidates = client.searchByAddress("부산 남구");

        // then
        assertThat(lastRawQuery.get()).contains("query=");
        assertThat(lastRawQuery.get()).contains("size=15");
        assertThat(candidates).hasSize(1);
        assertThat(candidates.get(0).name()).isEqualTo("부산 남구 대연동");
        assertThat(candidates.get(0).latitude()).isEqualTo(35.1341);
        assertThat(candidates.get(0).longitude()).isEqualTo(129.1001);
    }

    private static class JsonHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            lastRawQuery.set(exchange.getRequestURI().getRawQuery());
            String responseBody = """
                    {
                      "documents": [
                        {
                          "address_name": "부산 남구 대연동",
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
}
