package com.matstar.restaurant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.identity.repository.AuthIdentityRepository;
import com.matstar.auth.login.domain.AuthProvider;
import com.matstar.auth.login.dto.SocialLoginRequest;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import com.matstar.restaurant.repository.RestaurantSaveRepository;
import com.matstar.support.TestDatabaseCleaner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("가고 싶은 식당 저장 컨트롤러")
class RestaurantSaveControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RestaurantRepository restaurantRepository;

    @Autowired
    private RestaurantSaveRepository restaurantSaveRepository;

    @Autowired
    private AuthIdentityRepository authIdentityRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    @Test
    @DisplayName("같은 식당을 여러 번 저장해도 하나만 생성된다")
    void saveCreatesOnlyOneRecordForSameRestaurant() throws Exception {
        // given
        RestaurantEntity restaurant = saveRestaurant("save-duplicate", "중복 저장 식당");
        AuthSession session = loginAndGetSession("restaurant-save-duplicate");

        // when
        saveRestaurant(session.accessToken(), restaurant.getId());
        saveRestaurant(session.accessToken(), restaurant.getId());

        // then
        assertThat(restaurantSaveRepository.count()).isEqualTo(1);
        assertThat(restaurantSaveRepository.existsByProfileIdAndRestaurantId(session.profileId(), restaurant.getId())).isTrue();
    }

    @Test
    @DisplayName("저장 해제는 이미 해제된 식당에도 성공한다")
    void deleteSucceedsWhenRestaurantIsAlreadyUnsaved() throws Exception {
        // given
        RestaurantEntity restaurant = saveRestaurant("save-delete", "저장 해제 식당");
        AuthSession session = loginAndGetSession("restaurant-save-delete");
        saveRestaurant(session.accessToken(), restaurant.getId());

        // when
        deleteSavedRestaurant(session.accessToken(), restaurant.getId());
        deleteSavedRestaurant(session.accessToken(), restaurant.getId());

        // then
        assertThat(restaurantSaveRepository.count()).isZero();
    }

    @Test
    @DisplayName("저장 목록은 최신순으로 커서 페이지를 반환한다")
    void getSavedRestaurantsReturnsLatestFirstWithCursor() throws Exception {
        // given
        RestaurantEntity firstRestaurant = saveRestaurant("save-page-1", "첫 번째 식당");
        RestaurantEntity secondRestaurant = saveRestaurant("save-page-2", "두 번째 식당");
        RestaurantEntity thirdRestaurant = saveRestaurant("save-page-3", "세 번째 식당");
        AuthSession session = loginAndGetSession("restaurant-save-page");
        saveRestaurant(session.accessToken(), firstRestaurant.getId());
        saveRestaurant(session.accessToken(), secondRestaurant.getId());
        saveRestaurant(session.accessToken(), thirdRestaurant.getId());

        // when
        String firstPageBody = mockMvc.perform(get("/api/restaurant-saves")
                        .header("Authorization", "Bearer " + session.accessToken())
                        .param("limit", "2"))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.items.length()").value(2))
                .andExpect(jsonPath("$.content.items[0].restaurantId").value(thirdRestaurant.getId().intValue()))
                .andExpect(jsonPath("$.content.items[0].name").value(thirdRestaurant.getName()))
                .andExpect(jsonPath("$.content.items[0].address").value(thirdRestaurant.getAddress()))
                .andExpect(jsonPath("$.content.items[0].latitude").value(thirdRestaurant.getLatitude()))
                .andExpect(jsonPath("$.content.items[0].longitude").value(thirdRestaurant.getLongitude()))
                .andExpect(jsonPath("$.content.items[0].savedAt").exists())
                .andExpect(jsonPath("$.content.items[1].restaurantId").value(secondRestaurant.getId().intValue()))
                .andExpect(jsonPath("$.content.hasNext").value(true))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String nextCursor = objectMapper.readTree(firstPageBody).path("content").path("nextCursor").asText();

        // then
        mockMvc.perform(get("/api/restaurant-saves")
                        .header("Authorization", "Bearer " + session.accessToken())
                        .param("limit", "2")
                        .param("cursor", nextCursor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.items.length()").value(1))
                .andExpect(jsonPath("$.content.items[0].restaurantId").value(firstRestaurant.getId().intValue()))
                .andExpect(jsonPath("$.content.hasNext").value(false))
                .andExpect(jsonPath("$.content.nextCursor").isEmpty());
    }

    @Test
    @DisplayName("존재하지 않는 식당은 저장할 수 없다")
    void saveRejectsMissingRestaurant() throws Exception {
        // given
        AuthSession session = loginAndGetSession("restaurant-save-missing");

        // when
        mockMvc.perform(put("/api/restaurant-saves/{restaurantId}", 999L)
                        .header("Authorization", "Bearer " + session.accessToken()))
                // then
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    private RestaurantEntity saveRestaurant(String providerPlaceId, String name) {
        return restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                providerPlaceId,
                name,
                "음식점 > 한식",
                "부산 남구 용소로 34번길 17",
                35.1355,
                129.1011
        ));
    }

    private void saveRestaurant(String accessToken, Long restaurantId) throws Exception {
        mockMvc.perform(put("/api/restaurant-saves/{restaurantId}", restaurantId)
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));
    }

    private void deleteSavedRestaurant(String accessToken, Long restaurantId) throws Exception {
        mockMvc.perform(delete("/api/restaurant-saves/{restaurantId}", restaurantId)
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));
    }

    private AuthSession loginAndGetSession(String externalToken) throws Exception {
        String responseBody = mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(new SocialLoginRequest(
                                AuthProvider.KAKAO,
                                "kakao-token-" + externalToken
                        ))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        JsonNode content = objectMapper.readTree(responseBody).path("content");
        return new AuthSession(
                content.path("accessToken").asText(),
                content.path("profile").path("id").asLong()
        );
    }

    private record AuthSession(String accessToken, Long profileId) {
    }
}
