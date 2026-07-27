package com.matstar.restaurant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.restaurant.entity.RestaurantEntity;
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

@DisplayName("카카오 로컬 식당 클라이언트")
class KakaoLocalRestaurantClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("키워드 검색은 음식점(FD6)만 반환한다")
    void searchByKeywordReturnsOnlyFoodRestaurants() throws IOException {
        // given
        AtomicReference<String> requestedQuery = new AtomicReference<>();
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v2/local/search/keyword.json", exchange -> {
            requestedQuery.set(exchange.getRequestURI().getQuery());
            respond(
                    exchange,
                    200,
                    """
                            {
                              "documents": [
                                {
                                  "id": "food-1",
                                  "place_name": "국밥집",
                                  "category_group_code": "FD6",
                                  "category_name": "음식점 > 한식",
                                  "road_address_name": "부산 남구 용소로 34번길 17",
                                  "address_name": "부산 남구 대연동 123-4",
                                  "x": "129.0756",
                                  "y": "35.1796"
                                },
                                {
                                  "id": "cafe-1",
                                  "place_name": "카페",
                                  "category_group_code": "CE7",
                                  "category_name": "음식점 > 카페",
                                  "road_address_name": "부산 남구 대연동 999-1",
                                  "address_name": "부산 남구 대연동 999-1",
                                  "x": "129.0760",
                                  "y": "35.1798"
                                }
                              ]
                            }
                            """
            );
        });
        server.start();

        KakaoLocalRestaurantClient client = new KakaoLocalRestaurantClient(objectMapper);
        ReflectionTestUtils.setField(client, "restApiKey", "test-rest-api-key");
        ReflectionTestUtils.setField(client, "baseUrl", "http://localhost:" + server.getAddress().getPort());

        // when
        List<RestaurantEntity> restaurants = client.searchByKeyword("국밥", 35.1796, 129.0756, 10);

        // then
        assertThat(requestedQuery.get()).contains("category_group_code=FD6");
        assertThat(requestedQuery.get()).contains("size=10");
        assertThat(requestedQuery.get()).contains("x=129.0756");
        assertThat(requestedQuery.get()).contains("y=35.1796");
        assertThat(restaurants).hasSize(1);
        assertThat(restaurants.get(0).getProviderPlaceId()).isEqualTo("food-1");
        assertThat(restaurants.get(0).getName()).isEqualTo("국밥집");
        assertThat(restaurants.get(0).getCategory()).isEqualTo("한식");
        assertThat(restaurants.get(0).getCategoryKey()).isEqualTo("한식");
    }

    @Test
    @DisplayName("주변 식당 검색은 음식점(FD6)만 반환한다")
    void searchNearbyReturnsOnlyFoodRestaurants() throws IOException {
        // given
        AtomicReference<String> requestedQuery = new AtomicReference<>();
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v2/local/search/category.json", exchange -> {
            requestedQuery.set(exchange.getRequestURI().getQuery());
            respond(
                    exchange,
                    200,
                    """
                            {
                              "documents": [
                                {
                                  "id": "food-2",
                                  "place_name": "국밥집",
                                  "category_group_code": "FD6",
                                  "category_name": "음식점 > 한식",
                                  "road_address_name": "부산 남구 용소로 34번길 17",
                                  "address_name": "부산 남구 대연동 123-4",
                                  "x": "129.0756",
                                  "y": "35.1796"
                                },
                                {
                                  "id": "store-1",
                                  "place_name": "편의점",
                                  "category_group_code": "CS2",
                                  "category_name": "편의점",
                                  "road_address_name": "부산 남구 대연동 999-1",
                                  "address_name": "부산 남구 대연동 999-1",
                                  "x": "129.0760",
                                  "y": "35.1798"
                                }
                              ]
                            }
                            """
            );
        });
        server.start();

        KakaoLocalRestaurantClient client = new KakaoLocalRestaurantClient(objectMapper);
        ReflectionTestUtils.setField(client, "restApiKey", "test-rest-api-key");
        ReflectionTestUtils.setField(client, "baseUrl", "http://localhost:" + server.getAddress().getPort());

        // when
        List<RestaurantEntity> restaurants = client.searchNearby(35.1796, 129.0756, 200, 10);

        // then
        assertThat(requestedQuery.get()).contains("category_group_code=FD6");
        assertThat(requestedQuery.get()).contains("radius=200");
        assertThat(requestedQuery.get()).contains("size=10");
        assertThat(requestedQuery.get()).contains("x=129.0756");
        assertThat(requestedQuery.get()).contains("y=35.1796");
        assertThat(restaurants).hasSize(1);
        assertThat(restaurants.get(0).getProviderPlaceId()).isEqualTo("food-2");
        assertThat(restaurants.get(0).getName()).isEqualTo("국밥집");
        assertThat(restaurants.get(0).getCategory()).isEqualTo("한식");
        assertThat(restaurants.get(0).getCategoryKey()).isEqualTo("한식");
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
