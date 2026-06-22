package com.matstar.rating;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.api.dto.SocialLoginRequest;
import com.matstar.auth.domain.AuthProvider;
import com.matstar.auth.repository.AuthIdentityRepository;
import com.matstar.auth.repository.ProfileRepository;
import com.matstar.rating.repository.IdempotencyRecordRepository;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RatingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RestaurantRepository restaurantRepository;

    @Autowired
    private RatingRepository ratingRepository;

    @Autowired
    private IdempotencyRecordRepository idempotencyRecordRepository;

    @Autowired
    private AuthIdentityRepository authIdentityRepository;

    @Autowired
    private ProfileRepository profileRepository;

    @BeforeEach
    void setUp() {
        ratingRepository.deleteAll();
        idempotencyRecordRepository.deleteAll();
        authIdentityRepository.deleteAll();
        profileRepository.deleteAll();
        restaurantRepository.deleteAll();
    }

    @Test
    void createRatingStoresOnceForSameIdempotencyKey() throws Exception {
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "rating-test-1",
                "평점 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        String accessToken = loginAndGetAccessToken("rating-token-1");
        String requestBody = """
                {
                  "restaurantId": %d,
                  "score": 4.5
                }
                """.formatted(restaurant.getId());

        JsonNode firstResponse = postRating(accessToken, "rating-key-1", requestBody);
        JsonNode secondResponse = postRating(accessToken, "rating-key-1", requestBody);

        assertThat(firstResponse.path("content").path("id").asLong())
                .isEqualTo(secondResponse.path("content").path("id").asLong());
        assertThat(firstResponse.path("content").path("restaurantId").asLong())
                .isEqualTo(restaurant.getId());
        assertThat(firstResponse.path("content").path("review").isNull()).isTrue();
        assertThat(ratingRepository.count()).isEqualTo(1);
        assertThat(idempotencyRecordRepository.count()).isEqualTo(1);
    }

    @Test
    void createRatingRejectsDuplicateRestaurantForSameUser() throws Exception {
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "rating-test-2",
                "중복 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        String accessToken = loginAndGetAccessToken("rating-token-2");
        String requestBody = """
                {
                  "restaurantId": %d,
                  "score": 4.0
                }
                """.formatted(restaurant.getId());

        mockMvc.perform(post("/api/ratings")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", "rating-key-2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/ratings")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", "rating-key-3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_RATING"));

        assertThat(ratingRepository.count()).isEqualTo(1);
        assertThat(idempotencyRecordRepository.count()).isEqualTo(1);
    }

    @Test
    void createRatingRejectsMissingIdempotencyKey() throws Exception {
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "rating-test-3",
                "헤더 누락 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        String accessToken = loginAndGetAccessToken("rating-token-3");
        String requestBody = """
                {
                  "restaurantId": %d,
                  "score": 4.0
                }
                """.formatted(restaurant.getId());

        mockMvc.perform(post("/api/ratings")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void createRatingRejectsInvalidBody() throws Exception {
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "rating-test-4",
                "바디 오류 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        String accessToken = loginAndGetAccessToken("rating-token-4");
        String requestBody = """
                {
                  "restaurantId": %d
                }
                """.formatted(restaurant.getId());

        mockMvc.perform(post("/api/ratings")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", "rating-key-4")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    private JsonNode postRating(String accessToken, String idempotencyKey, String requestBody) throws Exception {
        String responseBody = mockMvc.perform(post("/api/ratings")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.review").value(nullValue()))
                .andReturn()
                .getResponse()
                .getContentAsString();

        return objectMapper.readTree(responseBody);
    }

    private String loginAndGetAccessToken(String externalToken) throws Exception {
        SocialLoginRequest request = new SocialLoginRequest(AuthProvider.KAKAO, externalToken, null);
        String responseBody = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode root = objectMapper.readTree(responseBody);
        return root.path("content").path("accessToken").asText();
    }
}
