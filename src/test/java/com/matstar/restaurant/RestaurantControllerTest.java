package com.matstar.restaurant;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.restaurant.api.dto.RestaurantResolveRequest;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.service.KakaoLocalRestaurantClient;
import com.matstar.restaurant.repository.RestaurantRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import com.matstar.support.TestDatabaseCleaner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("식당 컨트롤러")
class RestaurantControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RestaurantRepository restaurantRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockBean
    private KakaoLocalRestaurantClient kakaoLocalRestaurantClient;

    @BeforeEach
    void setUp() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    @Test
    @WithMockUser
    @DisplayName("주변 식당은 재계산한 거리순으로 반환된다")
    void nearbyReturnsRestaurantsSortedByRecalculatedDistance() throws Exception {
        // given
        RestaurantEntity firstRestaurant = new RestaurantEntity(
                "KAKAO",
                "p1",
                "가까운 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        );
        RestaurantEntity secondRestaurant = new RestaurantEntity(
                "KAKAO",
                "p2",
                "먼 식당",
                "한식",
                "서울",
                37.5765,
                126.9880
        );
        when(kakaoLocalRestaurantClient.searchNearby(37.5665, 126.9780, 200, 10))
                .thenReturn(List.of(firstRestaurant, secondRestaurant));

        // when
        mockMvc.perform(get("/api/restaurants/nearby")
                        .param("latitude", "37.5665")
                        .param("longitude", "126.9780")
                        .param("radiusMeters", "2000")
                        .param("limit", "10"))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content[0].name").value("가까운 식당"))
                .andExpect(jsonPath("$.content[0].providerPlaceId").value("p1"))
                .andExpect(jsonPath("$.content[0].distanceMeters").value(0))
                .andExpect(jsonPath("$.content[1].name").value("먼 식당"));

        assertThat(restaurantRepository.count()).isZero();
        verify(kakaoLocalRestaurantClient).searchNearby(37.5665, 126.9780, 200, 10);
    }

    @Test
    @WithMockUser
    @DisplayName("검색어에 포함된 식당만 반환된다")
    void searchReturnsRestaurantsByKeyword() throws Exception {
        // given
        RestaurantEntity restaurant = new RestaurantEntity(
                "KAKAO",
                "p3",
                "국밥집",
                "한식",
                "부산",
                35.1796,
                129.0756
        );
        when(kakaoLocalRestaurantClient.searchByKeyword("국밥", 35.1796, 129.0756, 10))
                .thenReturn(List.of(restaurant));

        // when
        mockMvc.perform(get("/api/restaurants/search")
                        .param("query", "국밥")
                        .param("latitude", "35.1796")
                        .param("longitude", "129.0756")
                        .param("limit", "10"))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].name").value("국밥집"))
                .andExpect(jsonPath("$.content[0].providerPlaceId").value("p3"));

        assertThat(restaurantRepository.count()).isZero();
    }

    @Test
    @WithMockUser
    @DisplayName("주변 식당 조회는 잘못된 limit를 거부한다")
    void nearbyRejectsInvalidLimit() throws Exception {
        // given

        // when
        mockMvc.perform(get("/api/restaurants/nearby")
                        .param("latitude", "37.5665")
                        .param("longitude", "126.9780")
                        .param("radiusMeters", "2000")
                        .param("limit", "-1"))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @WithMockUser
    @DisplayName("주변 식당 조회는 잘못된 반경을 거부한다")
    void nearbyRejectsInvalidRadius() throws Exception {
        // given

        // when
        mockMvc.perform(get("/api/restaurants/nearby")
                        .param("latitude", "37.5665")
                        .param("longitude", "126.9780")
                        .param("radiusMeters", "0")
                        .param("limit", "10"))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @WithMockUser
    @DisplayName("검색은 공백 쿼리를 거부한다")
    void searchRejectsBlankQuery() throws Exception {
        // given

        // when
        mockMvc.perform(get("/api/restaurants/search")
                        .param("query", "   ")
                        .param("limit", "10"))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @WithMockUser
    @DisplayName("검색은 유니코드 공백만 있는 쿼리를 거부한다")
    void searchRejectsUnicodeWhitespaceOnlyQuery() throws Exception {
        // given

        // when
        mockMvc.perform(get("/api/restaurants/search")
                        .param("query", "\u00A0")
                        .param("limit", "10"))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));

        verifyNoInteractions(kakaoLocalRestaurantClient);
    }

    @Test
    @WithMockUser
    @DisplayName("검색은 좌표가 한쪽만 들어오면 거부한다")
    void searchRejectsPartialCoordinates() throws Exception {
        // given

        // when
        mockMvc.perform(get("/api/restaurants/search")
                        .param("query", "국밥")
                        .param("latitude", "35.1796")
                        .param("limit", "10"))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @WithMockUser
    @DisplayName("주변 식당 조회는 반경과 limit를 카카오 상한으로 잘라 전달한다")
    void nearbyCapsRadiusAndLimitToKakaoMaximum() throws Exception {
        // given
        when(kakaoLocalRestaurantClient.searchNearby(37.5665, 126.9780, 200, 15))
                .thenReturn(List.of());

        // when
        mockMvc.perform(get("/api/restaurants/nearby")
                        .param("latitude", "37.5665")
                        .param("longitude", "126.9780")
                        .param("radiusMeters", "2000")
                        .param("limit", "50"))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        verify(kakaoLocalRestaurantClient).searchNearby(37.5665, 126.9780, 200, 15);
    }

    @Test
    @WithMockUser
    @DisplayName("선택한 식당만 DB에 저장한다")
    void resolvePersistsSelectedRestaurant() throws Exception {
        // given
        RestaurantResolveRequest request = new RestaurantResolveRequest(
                "KAKAO",
                "resolve-1",
                "선택한 식당",
                "한식",
                "부산 남구 용소로 34번길 17",
                "부산 남구 대연동 123-4",
                35.1341,
                129.1001
        );

        // when
        mockMvc.perform(post("/api/restaurants/resolve")
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.id").isNumber())
                .andExpect(jsonPath("$.content.name").value("선택한 식당"));

        assertThat(restaurantRepository.count()).isEqualTo(1);
    }

    @Test
    @WithMockUser
    @DisplayName("식당 저장 요청은 provider 길이를 거부한다")
    void resolveRejectsLongProvider() throws Exception {
        // given
        RestaurantResolveRequest request = new RestaurantResolveRequest(
                "K".repeat(31),
                "resolve-1",
                "선택한 식당",
                "한식",
                "부산 남구 용소로 34번길 17",
                "부산 남구 대연동 123-4",
                35.1341,
                129.1001
        );

        // when
        mockMvc.perform(post("/api/restaurants/resolve")
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @WithMockUser
    @DisplayName("식당 저장 요청은 providerPlaceId 길이를 거부한다")
    void resolveRejectsLongProviderPlaceId() throws Exception {
        // given
        RestaurantResolveRequest request = new RestaurantResolveRequest(
                "KAKAO",
                "p".repeat(101),
                "선택한 식당",
                "한식",
                "부산 남구 용소로 34번길 17",
                "부산 남구 대연동 123-4",
                35.1341,
                129.1001
        );

        // when
        mockMvc.perform(post("/api/restaurants/resolve")
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }
}
