package com.matstar.location.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.location.domain.LocationSearchCandidate;
import com.matstar.location.domain.LocationSearchType;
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
import java.util.stream.Stream;

@Component
@RequiredArgsConstructor
public class KakaoLocalLocationClient {

    private static final String DEFAULT_BASE_URL = "https://dapi.kakao.com";
    private static final int DEFAULT_LIMIT = 15;
    private static final String SUBWAY_STATION_CATEGORY_GROUP_CODE = "SW8";

    private final ObjectMapper objectMapper;

    @Value("${kakao.local.rest-api-key:}")
    private String restApiKey;

    @Value("${kakao.local.base-url:" + DEFAULT_BASE_URL + "}")
    private String baseUrl;

    public List<LocationSearchCandidate> searchByAddress(String query) {
        validateConfiguration();

        String encodedQuery = URLEncoder.encode(query, StandardCharsets.UTF_8);
        String uri = baseUrl + "/v2/local/search/address.json?query=" + encodedQuery
                + "&size=" + DEFAULT_LIMIT;
        return fetchAddressLocations(uri, query);
    }

    public List<LocationSearchCandidate> searchSubwayStations(String query) {
        validateConfiguration();

        String encodedQuery = URLEncoder.encode(query, StandardCharsets.UTF_8);
        String uri = baseUrl + "/v2/local/search/keyword.json?query=" + encodedQuery
                + "&category_group_code=" + SUBWAY_STATION_CATEGORY_GROUP_CODE
                + "&size=" + DEFAULT_LIMIT;
        return fetchSubwayStations(uri);
    }

    private void validateConfiguration() {
        if (restApiKey == null || restApiKey.isBlank()) {
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        }
    }

    private List<LocationSearchCandidate> fetchAddressLocations(String uri, String query) {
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

            KakaoLocalAddressSearchResponse kakaoResponse =
                    objectMapper.readValue(response.body(), KakaoLocalAddressSearchResponse.class);
            return kakaoResponse.documents().stream()
                    .filter(document -> document.addressName() != null && !document.addressName().isBlank())
                    .filter(document -> document.x() != null && !document.x().isBlank())
                    .filter(document -> document.y() != null && !document.y().isBlank())
                    .map(document -> toAddressCandidate(document, query))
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

    private List<LocationSearchCandidate> fetchSubwayStations(String uri) {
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

            KakaoLocalKeywordSearchResponse kakaoResponse =
                    objectMapper.readValue(response.body(), KakaoLocalKeywordSearchResponse.class);
            return kakaoResponse.documents().stream()
                    .filter(document -> SUBWAY_STATION_CATEGORY_GROUP_CODE.equals(document.categoryGroupCode()))
                    .filter(document -> document.placeName() != null && !document.placeName().isBlank())
                    .filter(document -> document.x() != null && !document.x().isBlank())
                    .filter(document -> document.y() != null && !document.y().isBlank())
                    .map(document -> new LocationSearchCandidate(
                            LocationSearchType.SUBWAY_STATION,
                            document.placeName(),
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

    private LocationSearchCandidate toAddressCandidate(Document document, String query) {
        if ("REGION".equals(document.addressType())) {
            return new LocationSearchCandidate(
                    LocationSearchType.ADMINISTRATIVE_AREA,
                    resolveAdministrativeAreaName(document, query),
                    resolveAdministrativeAreaSubtitle(document, query),
                    parseDouble(document.y()),
                    parseDouble(document.x())
            );
        }

        return new LocationSearchCandidate(
                LocationSearchType.ADDRESS,
                document.addressName(),
                resolveAddressSubtitle(document),
                parseDouble(document.y()),
                parseDouble(document.x())
        );
    }

    private String resolveAdministrativeAreaName(Document document, String query) {
        Address address = document.address();
        if (address == null) {
            return document.addressName();
        }

        return regionNames(address)
                .filter(value -> value != null && !value.isBlank())
                .filter(value -> normalize(value).equals(normalize(query)))
                .findFirst()
                .orElse(document.addressName());
    }

    private String resolveAdministrativeAreaSubtitle(Document document, String query) {
        Address address = document.address();
        if (address == null) {
            return null;
        }

        String name = resolveAdministrativeAreaName(document, query);
        return regionNames(address)
                .filter(value -> value != null && !value.isBlank())
                .filter(value -> !value.equals(name))
                .reduce((left, right) -> left + " " + right)
                .orElse(null);
    }

    private String resolveAddressSubtitle(Document document) {
        Address address = document.address();
        if (address == null) {
            return null;
        }

        return regionNames(address)
                .filter(value -> value != null && !value.isBlank())
                .reduce((left, right) -> left + " " + right)
                .orElse(null);
    }

    private Stream<String> regionNames(Address address) {
        return Stream.of(
                address.region1DepthName(),
                address.region2DepthName(),
                address.region3DepthHName(),
                address.region3DepthName()
        );
    }

    private String firstNonBlank(String first, String second) {
        if (first != null && !first.isBlank()) {
            return first;
        }
        return second;
    }

    private String normalize(String value) {
        return value.replaceAll("\\s+", "");
    }

    private Double parseDouble(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return Double.parseDouble(value);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record KakaoLocalAddressSearchResponse(
            List<Document> documents
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Document(
            @JsonProperty("address_name") String addressName,
            @JsonProperty("address_type") String addressType,
            Address address,
            String x,
            String y
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Address(
            @JsonProperty("region_1depth_name") String region1DepthName,
            @JsonProperty("region_2depth_name") String region2DepthName,
            @JsonProperty("region_3depth_name") String region3DepthName,
            @JsonProperty("region_3depth_h_name") String region3DepthHName
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record KakaoLocalKeywordSearchResponse(
            List<KeywordDocument> documents
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record KeywordDocument(
            @JsonProperty("place_name") String placeName,
            @JsonProperty("category_group_code") String categoryGroupCode,
            @JsonProperty("road_address_name") String roadAddressName,
            @JsonProperty("address_name") String addressName,
            String x,
            String y
    ) {
    }
}
