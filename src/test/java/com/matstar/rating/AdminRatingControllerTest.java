package com.matstar.rating;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.login.domain.AuthProvider;
import com.matstar.auth.login.dto.SocialLoginRequest;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import com.matstar.support.AdminTestSession;
import com.matstar.support.TestDatabaseCleaner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("관리자 평점 삭제")
class AdminRatingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RestaurantRepository restaurantRepository;

    @Autowired
    private RatingRepository ratingRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    @Test
    @DisplayName("관리자는 신고 대상 평점을 삭제하고 모든 평점 조회에서 제외한다")
    void deleteRatingRemovesItFromRatingQueries() throws Exception {
        // given
        AuthSession owner = login("rating-admin-owner");
        RestaurantEntity restaurant = saveRestaurant();
        Long ratingId = createRating(owner.accessToken(), restaurant.getId());

        // when
        mockMvc.perform(delete("/api/admin/ratings/{ratingId}", ratingId)
                        .with(AdminTestSession.login(mockMvc, objectMapper)))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        assertThat(ratingRepository.findById(ratingId)).isEmpty();

        mockMvc.perform(get("/api/ratings/me")
                .header("Authorization", "Bearer " + owner.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.content").isEmpty())
                .andExpect(jsonPath("$.content.totalCount").value(0))
                .andExpect(jsonPath("$.content.averageScore").value(nullValue()));

        mockMvc.perform(get("/api/ratings/restaurants/{restaurantId}", restaurant.getId())
                        .header("Authorization", "Bearer " + owner.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.myRating").doesNotExist());

        mockMvc.perform(get("/api/map/ratings")
                        .header("Authorization", "Bearer " + owner.accessToken())
                        .param("bbox", "126.9,37.5,127.0,37.6"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.items").isEmpty());
    }

    @Test
    @DisplayName("관리자 평점 삭제는 일반 사용자 인증만으로 수행할 수 없다")
    void deleteRatingRejectsRegularUser() throws Exception {
        // given
        AuthSession owner = login("rating-admin-regular-user");
        Long ratingId = createRating(owner.accessToken(), saveRestaurant().getId());

        // when / then
        mockMvc.perform(delete("/api/admin/ratings/{ratingId}", ratingId)
                        .header("Authorization", "Bearer " + owner.accessToken()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("관리자 평점 삭제는 CSRF 토큰이 없으면 거부한다")
    void deleteRatingRejectsMissingCsrfToken() throws Exception {
        // given
        AuthSession owner = login("rating-admin-csrf");
        Long ratingId = createRating(owner.accessToken(), saveRestaurant().getId());
        AdminTestSession.AdminSession session = AdminTestSession.login(mockMvc, objectMapper);

        // when / then
        mockMvc.perform(delete("/api/admin/ratings/{ratingId}", ratingId)
                        .cookie(session.cookie()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        assertThat(ratingRepository.findById(ratingId)).isPresent();
    }

    @Test
    @DisplayName("관리자 평점 삭제는 존재하지 않는 평점에 대해 404를 반환한다")
    void deleteRatingRejectsMissingRating() throws Exception {
        // when / then
        mockMvc.perform(delete("/api/admin/ratings/{ratingId}", 999L)
                        .with(AdminTestSession.login(mockMvc, objectMapper)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("관리자 평점 삭제는 양수가 아닌 평점 ID를 거부한다")
    void deleteRatingRejectsNonPositiveRatingId() throws Exception {
        // when / then
        mockMvc.perform(delete("/api/admin/ratings/{ratingId}", 0)
                        .with(AdminTestSession.login(mockMvc, objectMapper)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));

        mockMvc.perform(delete("/api/admin/ratings/{ratingId}", -1)
                        .with(AdminTestSession.login(mockMvc, objectMapper)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    private AuthSession login(String externalToken) throws Exception {
        String responseBody = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SocialLoginRequest(AuthProvider.KAKAO, externalToken))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode content = objectMapper.readTree(responseBody).path("content");
        return new AuthSession(content.path("accessToken").asText());
    }

    private RestaurantEntity saveRestaurant() {
        return restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "admin-rating-restaurant",
                "관리자 삭제 식당",
                "음식점 > 한식",
                "서울특별시 중구 세종대로 110",
                37.5665,
                126.9780
        ));
    }

    private Long createRating(String accessToken, Long restaurantId) throws Exception {
        String responseBody = mockMvc.perform(post("/api/ratings")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", "admin-rating-key-" + restaurantId + "-" + accessToken.hashCode())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "restaurantId": %d,
                                  "score": 4.5,
                                  "review": "신고 대상 평점"
                                }
                                """.formatted(restaurantId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(responseBody).path("content").path("id").asLong();
    }

    private record AuthSession(String accessToken) {
    }
}
