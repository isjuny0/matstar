package com.matstar.location.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.location.domain.LocationSearchCandidate;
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
public class KakaoLocalLocationClient {

    private static final String DEFAULT_BASE_URL = "https://dapi.kakao.com";

    private final ObjectMapper objectMapper;

    @Value("${kakao.local.rest-api-key:}")
    private String restApiKey;

    @Value("${kakao.local.base-url:" + DEFAULT_BASE_URL + "}")
    private String baseUrl;

    public List<LocationSearchCandidate> searchByKeyword(String query, int limit) {
        validateConfiguration();

        String encodedQuery = URLEncoder.encode(query, StandardCharsets.UTF_8);
        String uri = baseUrl + "/v2/local/search/keyword.json?query=" + encodedQuery
                + "&sort=accuracy"
                + "&size=" + limit;
        return fetchKeywordSearch(uri);
    }

    public List<LocationSearchCandidate> searchByAddress(String query, int limit) {
        validateConfiguration();

        String encodedQuery = URLEncoder.encode(query, StandardCharsets.UTF_8);
        String uri = baseUrl + "/v2/local/search/address.json?query=" + encodedQuery
                + "&analyze_type=similar"
                + "&size=" + limit;
        return fetchAddressSearch(uri);
    }

    private void validateConfiguration() {
        if (restApiKey == null || restApiKey.isBlank()) {
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        }
    }

    private List<LocationSearchCandidate> fetchKeywordSearch(String uri) {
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

            KeywordSearchResponse kakaoResponse = objectMapper.readValue(response.body(), KeywordSearchResponse.class);
            return kakaoResponse.documents().stream()
                    .filter(document -> document.placeName() != null && !document.placeName().isBlank())
                    .filter(document -> document.x() != null && !document.x().isBlank())
                    .filter(document -> document.y() != null && !document.y().isBlank())
                    .map(document -> new LocationSearchCandidate(
                            document.placeName(),
                            document.categoryName(),
                            firstNonBlank(document.roadAddressName(), document.addressName()),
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

    private List<LocationSearchCandidate> fetchAddressSearch(String uri) {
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

            AddressSearchResponse kakaoResponse = objectMapper.readValue(response.body(), AddressSearchResponse.class);
            return kakaoResponse.documents().stream()
                    .filter(document -> document.addressName() != null && !document.addressName().isBlank())
                    .filter(document -> document.x() != null && !document.x().isBlank())
                    .filter(document -> document.y() != null && !document.y().isBlank())
                    .map(document -> new LocationSearchCandidate(
                            document.addressName(),
                            null,
                            firstNonBlank(
                                    document.roadAddress() == null ? null : document.roadAddress().addressName(),
                                    document.addressName()
                            ),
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
    public record KeywordSearchResponse(
            List<KeywordDocument> documents
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AddressSearchResponse(
            List<AddressDocument> documents
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record KeywordDocument(
            @JsonProperty("place_name") String placeName,
            @JsonProperty("category_name") String categoryName,
            @JsonProperty("road_address_name") String roadAddressName,
            @JsonProperty("address_name") String addressName,
            String x,
            String y
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AddressDocument(
            @JsonProperty("address_name") String addressName,
            @JsonProperty("address_type") String addressType,
            @JsonProperty("road_address") RoadAddress roadAddress,
            String x,
            String y
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RoadAddress(
            @JsonProperty("address_name") String addressName
    ) {
    }
}
