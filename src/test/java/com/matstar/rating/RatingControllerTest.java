package com.matstar.rating;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.api.dto.SocialLoginRequest;
import com.matstar.auth.domain.AuthProvider;
import com.matstar.auth.repository.AuthIdentityRepository;
import com.matstar.auth.repository.ProfileRepository;
import com.matstar.rating.job.IdempotencyRecordCleanupScheduler;
import com.matstar.rating.repository.IdempotencyRecordRepository;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("평점 컨트롤러")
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

    @Autowired
    private IdempotencyRecordCleanupScheduler idempotencyRecordCleanupScheduler;

    @BeforeEach
    void setUp() {
        ratingRepository.deleteAll();
        idempotencyRecordRepository.deleteAll();
        authIdentityRepository.deleteAll();
        profileRepository.deleteAll();
        restaurantRepository.deleteAll();
    }

    @Test
    @DisplayName("같은 멱등 키는 한 번만 저장된다")
    void createRatingStoresOnceForSameIdempotencyKey() throws Exception {
        // given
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

        // when
        JsonNode firstResponse = postRating(accessToken, "rating-key-1", requestBody);
        JsonNode secondResponse = postRating(accessToken, "rating-key-1", requestBody);

        // then
        assertThat(firstResponse.path("content").path("id").asLong())
                .isEqualTo(secondResponse.path("content").path("id").asLong());
        assertThat(firstResponse.path("content").path("restaurantId").asLong())
                .isEqualTo(restaurant.getId());
        assertThat(firstResponse.path("content").path("review").isNull()).isTrue();
        assertThat(ratingRepository.count()).isEqualTo(1);
        assertThat(idempotencyRecordRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("만료된 멱등 레코드는 스케줄러가 정리한다")
    void createRatingCleansExpiredIdempotencyRecords() throws Exception {
        // given
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "rating-test-1-expired",
                "만료 정리 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        String accessToken = loginAndGetAccessToken("rating-token-1-expired");
        Long profileId = profileRepository.findAll().stream()
                .findFirst()
                .orElseThrow()
                .getId();
        idempotencyRecordRepository.save(new com.matstar.rating.entity.IdempotencyRecordEntity(
                new com.matstar.rating.entity.IdempotencyRecordId(profileId, "expired-key"),
                "expired-hash",
                "{}",
                Instant.now().minusSeconds(60)
        ));

        String requestBody = """
                {
                  "restaurantId": %d,
                  "score": 4.5
                }
                """.formatted(restaurant.getId());

        // when
        postRating(accessToken, "rating-key-expired-cleanup", requestBody);

        // then
        assertThat(idempotencyRecordRepository.count()).isEqualTo(2);

        idempotencyRecordCleanupScheduler.cleanupExpiredRecords();

        assertThat(idempotencyRecordRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 사용자와 식당 조합은 중복 평점을 허용하지 않는다")
    void createRatingRejectsDuplicateRestaurantForSameUser() throws Exception {
        // given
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

        // when
        mockMvc.perform(post("/api/ratings")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", "rating-key-2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk());

        // then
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
    @DisplayName("Idempotency-Key가 없으면 요청을 거부한다")
    void createRatingRejectsMissingIdempotencyKey() throws Exception {
        // given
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

        // when
        mockMvc.perform(post("/api/ratings")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("필수 필드가 없으면 요청을 거부한다")
    void createRatingRejectsInvalidBody() throws Exception {
        // given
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

        // when
        mockMvc.perform(post("/api/ratings")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", "rating-key-4")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("깨진 JSON 바디는 요청을 거부한다")
    void createRatingRejectsMalformedJson() throws Exception {
        // given
        String accessToken = loginAndGetAccessToken("rating-token-4-json");

        // when
        mockMvc.perform(post("/api/ratings")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", "rating-key-json-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"restaurantId\":1,\"score\":4.0"))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("작성자는 평점을 수정할 수 있다")
    void updateRatingAllowsOwnerToEditScoreAndReview() throws Exception {
        // given
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "rating-test-5",
                "수정 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        String accessToken = loginAndGetAccessToken("rating-token-5");
        String createRequestBody = """
                {
                  "restaurantId": %d,
                  "score": 4.0,
                  "review": "처음"
                }
                """.formatted(restaurant.getId());

        // when
        JsonNode created = postRating(accessToken, "rating-key-5", createRequestBody);
        Long ratingId = created.path("content").path("id").asLong();

        mockMvc.perform(patch("/api/ratings/{ratingId}", ratingId)
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "score": 5.0,
                                  "review": "수정됨"
                                }
                                """))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.id").value(ratingId.intValue()))
                .andExpect(jsonPath("$.content.score").value(5.0))
                .andExpect(jsonPath("$.content.review").value("수정됨"));

        assertThat(ratingRepository.findById(ratingId)).isPresent();
    }

    @Test
    @DisplayName("남의 평점은 수정할 수 없다")
    void updateRatingRejectsOtherUserRating() throws Exception {
        // given
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "rating-test-6",
                "권한 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        String ownerToken = loginAndGetAccessToken("rating-token-6-owner");
        String otherToken = loginAndGetAccessToken("rating-token-6-other");
        String createRequestBody = """
                {
                  "restaurantId": %d,
                  "score": 4.0
                }
                """.formatted(restaurant.getId());

        // when
        JsonNode created = postRating(ownerToken, "rating-key-6", createRequestBody);
        Long ratingId = created.path("content").path("id").asLong();

        // then
        mockMvc.perform(patch("/api/ratings/{ratingId}", ratingId)
                        .header("Authorization", "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "score": 3.5,
                                  "review": "다른 사람"
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("깨진 JSON 바디는 수정 요청도 거부한다")
    void updateRatingRejectsMalformedJson() throws Exception {
        // given
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "rating-test-6-json",
                "수정 JSON 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        String accessToken = loginAndGetAccessToken("rating-token-6-json");
        String createRequestBody = """
                {
                  "restaurantId": %d,
                  "score": 4.0
                }
                """.formatted(restaurant.getId());

        // when
        JsonNode created = postRating(accessToken, "rating-key-6-json", createRequestBody);
        Long ratingId = created.path("content").path("id").asLong();

        // then
        mockMvc.perform(patch("/api/ratings/{ratingId}", ratingId)
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\":5.0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("작성자는 평점을 삭제할 수 있다")
    void deleteRatingAllowsOwnerToRemoveRating() throws Exception {
        // given
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "rating-test-7",
                "삭제 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        String accessToken = loginAndGetAccessToken("rating-token-7");
        String requestBody = """
                {
                  "restaurantId": %d,
                  "score": 4.0
                }
                """.formatted(restaurant.getId());

        // when
        JsonNode created = postRating(accessToken, "rating-key-7", requestBody);
        Long ratingId = created.path("content").path("id").asLong();

        mockMvc.perform(delete("/api/ratings/{ratingId}", ratingId)
                        .header("Authorization", "Bearer " + accessToken))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        assertThat(ratingRepository.findById(ratingId)).isEmpty();
    }

    @Test
    @DisplayName("남의 평점은 삭제할 수 없다")
    void deleteRatingRejectsOtherUserRating() throws Exception {
        // given
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "rating-test-8",
                "삭제 권한 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        String ownerToken = loginAndGetAccessToken("rating-token-8-owner");
        String otherToken = loginAndGetAccessToken("rating-token-8-other");
        String requestBody = """
                {
                  "restaurantId": %d,
                  "score": 4.0
                }
                """.formatted(restaurant.getId());

        // when
        JsonNode created = postRating(ownerToken, "rating-key-8", requestBody);
        Long ratingId = created.path("content").path("id").asLong();

        // then
        mockMvc.perform(delete("/api/ratings/{ratingId}", ratingId)
                        .header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    private JsonNode postRating(String accessToken, String idempotencyKey, String requestBody) throws Exception {
        String responseBody = mockMvc.perform(post("/api/ratings")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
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
