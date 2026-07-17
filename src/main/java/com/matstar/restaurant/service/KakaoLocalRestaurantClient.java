package com.matstar.restaurant.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.restaurant.entity.RestaurantEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Component
@RequiredArgsConstructor
public class KakaoLocalRestaurantClient {

    private static final String PROVIDER = "KAKAO";
    private static final String CATEGORY_GROUP_CODE_FD6 = "FD6";
    private static final String DEFAULT_BASE_URL = "https://dapi.kakao.com";

    private final ObjectMapper objectMapper;

    @Value("${kakao.local.rest-api-key:}")
    private String restApiKey;

    @Value("${kakao.local.base-url:" + DEFAULT_BASE_URL + "}")
    private String baseUrl;

    public List<RestaurantEntity> searchNearby(double latitude, double longitude, int radiusMeters, int limit) {
        validateConfiguration();

        String uri = baseUrl + "/v2/local/search/category.json?category_group_code=" + CATEGORY_GROUP_CODE_FD6
                + "&x=" + longitude
                + "&y=" + latitude
                + "&radius=" + radiusMeters
                + "&size=" + limit;
        return fetchRestaurants(uri);
    }

    public List<RestaurantEntity> searchByKeyword(String query, Double latitude, Double longitude, int limit) {
        validateConfiguration();

        String encodedQuery = URLEncoder.encode(query, StandardCharsets.UTF_8);
        StringBuilder uri = new StringBuilder(baseUrl)
                .append("/v2/local/search/keyword.json?query=")
                .append(encodedQuery)
                .append("&category_group_code=")
                .append(CATEGORY_GROUP_CODE_FD6)
                .append("&size=")
                .append(limit);
        if (latitude != null && longitude != null) {
            uri.append("&x=").append(longitude);
            uri.append("&y=").append(latitude);
        }
        return fetchRestaurants(uri.toString());
    }

    private void validateConfiguration() {
        if (restApiKey == null || restApiKey.isBlank()) {
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        }
    }

    private List<RestaurantEntity> fetchRestaurants(String uri) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(uri))
                    .header("Authorization", "KakaoAK " + restApiKey)
                    .GET()
                    .build();
            HttpResponse<String> response = HttpClient.newHttpClient()
                    .send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
            }

            KakaoLocalSearchResponse kakaoResponse = objectMapper.readValue(response.body(), KakaoLocalSearchResponse.class);
            return kakaoResponse.documents().stream()
                    .filter(document -> document.id() != null && !document.id().isBlank())
                    .filter(document -> document.x() != null && !document.x().isBlank())
                    .filter(document -> document.y() != null && !document.y().isBlank())
                    .filter(this::isRestaurantCategory)
                    .map(document -> new RestaurantEntity(
                            PROVIDER,
                            document.id(),
                            document.placeName(),
                            document.categoryName(),
                            firstNonBlank(document.roadAddressName(), document.addressName()),
                            document.addressName(),
                            parseDouble(document.y()),
                            parseDouble(document.x())
                    ))
                    .toList();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        } catch (IOException ex) {
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        } catch (RuntimeException ex) {
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        }
    }

    private boolean isRestaurantCategory(Document document) {
        return CATEGORY_GROUP_CODE_FD6.equals(document.categoryGroupCode());
    }

    private String firstNonBlank(String first, String second) {
        if (first != null && !first.isBlank()) {
            return first;
        }
        return second;
    }

    private Double parseDouble(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return Double.parseDouble(value);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record KakaoLocalSearchResponse(
            List<Document> documents
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Document(
            String id,
            @JsonProperty("place_name") String placeName,
            @JsonProperty("category_group_code") String categoryGroupCode,
            @JsonProperty("category_name") String categoryName,
            @JsonProperty("road_address_name") String roadAddressName,
            @JsonProperty("address_name") String addressName,
            String x,
            String y
    ) {
    }
}
