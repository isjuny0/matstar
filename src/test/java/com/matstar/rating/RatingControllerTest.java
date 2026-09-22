package com.matstar.rating;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.login.dto.SocialLoginRequest;
import com.matstar.auth.login.domain.AuthProvider;
import com.matstar.auth.identity.repository.AuthIdentityRepository;
import com.matstar.friend.entity.FollowEntity;
import com.matstar.friend.repository.FollowRepository;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import com.matstar.support.TestDatabaseCleaner;
import com.matstar.support.AdminTestSession;

import java.time.Instant;
import java.sql.Timestamp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("평점 컨트롤러")
class RatingControllerTest {

    private static final String ADMIN_TOKEN = "test-admin-token";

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
    private FollowRepository followRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        TestDatabaseCleaner.clean(jdbcTemplate);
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
    @DisplayName("평점 생성은 0 이하 식당 ID를 거부한다")
    void createRatingRejectsNonPositiveRestaurantId() throws Exception {
        // given
        String accessToken = loginAndGetAccessToken("rating-token-invalid-restaurant-id");

        // when
        mockMvc.perform(post("/api/ratings")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", "rating-key-restaurant-id-zero")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "restaurantId": 0,
                                  "score": 4.0
                                }
                                """))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));

        mockMvc.perform(post("/api/ratings")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", "rating-key-restaurant-id-negative")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "restaurantId": -1,
                                  "score": 4.0
                                }
                                """))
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
    @DisplayName("같은 멱등 키에 다른 바디가 들어오면 충돌로 처리한다")
    void createRatingRejectsDifferentBodyForSameIdempotencyKey() throws Exception {
        // given
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "rating-test-4-conflict",
                "멱등성 충돌 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        String accessToken = loginAndGetAccessToken("rating-token-4-conflict");
        String firstRequestBody = """
                {
                  "restaurantId": %d,
                  "score": 4.0
                }
                """.formatted(restaurant.getId());
        String secondRequestBody = """
                {
                  "restaurantId": %d,
                  "score": 5.0
                }
                """.formatted(restaurant.getId());

        // when
        postRating(accessToken, "rating-key-conflict", firstRequestBody);

        // then
        mockMvc.perform(post("/api/ratings")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", "rating-key-conflict")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(secondRequestBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    @Test
    @DisplayName("평점 생성 점수는 범위를 벗어나면 거부한다")
    void createRatingRejectsInvalidScore() throws Exception {
        // given
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "rating-test-4-score",
                "점수 검증 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        String accessToken = loginAndGetAccessToken("rating-token-4-score");
        String requestBody = """
                {
                  "restaurantId": %d,
                  "score": 5.5
                }
                """.formatted(restaurant.getId());

        // when
        mockMvc.perform(post("/api/ratings")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", "rating-key-score")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("내 평점 목록은 방문일과 평점 ID 기준 커서 페이지로 반환된다")
    void getMyRatingsReturnsCursorPageInVisitedAtAndRatingIdDescendingOrder() throws Exception {
        // given
        RestaurantEntity firstRestaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "rating-list-1",
                "첫 번째 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        RestaurantEntity secondRestaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "rating-list-2",
                "두 번째 식당",
                "양식",
                "서울",
                37.5670,
                126.9790
        ));
        RestaurantEntity thirdRestaurant = restaurantRepository.save(new RestaurantEntity(
            "KAKAO",
            "rating-list-3",
            "세 번째 식당",
            "중식",
            "서울",
            37.5680,
            126.9800
        ));
        AuthSession owner = loginAndGetSession("rating-list-owner");

        JsonNode firstRating = postRating(owner.accessToken(), "rating-list-key-1", """
                {
                  "restaurantId": %d,
                  "score": 3.5
                }
                """.formatted(firstRestaurant.getId()));
        JsonNode secondRating = postRating(owner.accessToken(), "rating-list-key-2", """
                {
                  "restaurantId": %d,
                  "score": 4.5
                }
                """.formatted(secondRestaurant.getId()));
        JsonNode thirdRating = postRating(owner.accessToken(), "rating-list-key-3", """
                {
                  "restaurantId": %d,
                  "score": 5.0
                }
                """.formatted(thirdRestaurant.getId()));
        Instant latestVisitedAt = Instant.parse("2026-08-12T12:00:00Z");
        jdbcTemplate.update(
                "update ratings set visited_at = ? where id = ?",
                Timestamp.from(Instant.parse("2026-08-10T12:00:00Z")),
                firstRating.path("content").path("id").asLong()
        );
        jdbcTemplate.update(
                "update ratings set visited_at = ? where id = ?",
                Timestamp.from(latestVisitedAt),
                secondRating.path("content").path("id").asLong()
        );
        jdbcTemplate.update(
                "update ratings set visited_at = ? where id = ?",
                Timestamp.from(latestVisitedAt),
                thirdRating.path("content").path("id").asLong()
        );

        // when
        String firstPageBody = mockMvc.perform(get("/api/ratings/me")
                        .header("Authorization", "Bearer " + owner.accessToken())
                        .param("size", "2"))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.content.length()").value(2))
                .andExpect(jsonPath("$.content.content[0].ratingId").value(thirdRating.path("content").path("id").asInt()))
                .andExpect(jsonPath("$.content.content[0].restaurantId").value(thirdRestaurant.getId().intValue()))
                .andExpect(jsonPath("$.content.content[0].restaurantName").value(thirdRestaurant.getName()))
                .andExpect(jsonPath("$.content.content[0].restaurantCategory").value(thirdRestaurant.getCategory()))
                .andExpect(jsonPath("$.content.content[0].visitedAt").value("2026-08-12"))
                .andExpect(jsonPath("$.content.content[1].ratingId").value(secondRating.path("content").path("id").asInt()))
                .andExpect(jsonPath("$.content.hasNext").value(true))
                .andExpect(jsonPath("$.content.totalCount").value(3))
                .andExpect(jsonPath("$.content.averageScore").value(4.3))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String nextCursor = objectMapper.readTree(firstPageBody).path("content").path("nextCursor").asText();

        mockMvc.perform(get("/api/ratings/me")
                        .header("Authorization", "Bearer " + owner.accessToken())
                        .param("size", "2")
                        .param("cursor", nextCursor))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.content.length()").value(1))
                .andExpect(jsonPath("$.content.content[0].ratingId").value(firstRating.path("content").path("id").asInt()))
                .andExpect(jsonPath("$.content.content[0].restaurantId").value(firstRestaurant.getId().intValue()))
                .andExpect(jsonPath("$.content.hasNext").value(false))
                .andExpect(jsonPath("$.content.totalCount").value(3))
                .andExpect(jsonPath("$.content.averageScore").value(4.3))
                .andExpect(jsonPath("$.content.nextCursor").isEmpty());
    }

    @Test
    @DisplayName("표현 범위를 벗어난 내 평점 커서는 잘못된 요청으로 처리한다")
    void getMyRatingsRejectsOutOfRangeCursor() throws Exception {
        // given
        AuthSession owner = loginAndGetSession("rating-list-invalid-cursor-owner");
        String outOfRangeCursor = "OTIyMzM3MjAzNjg1NDc3NTgwNzowOjE";

        // when
        mockMvc.perform(get("/api/ratings/me")
                        .header("Authorization", "Bearer " + owner.accessToken())
                        .param("cursor", outOfRangeCursor))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("평점 생성 시 리뷰 공백을 정규화한다")
    void createRatingNormalizesReviewWhitespace() throws Exception {
        // given
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "rating-review-normalize",
                "리뷰 정규화 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        String accessToken = loginAndGetAccessToken("rating-review-normalize-owner");
        String review = "  음식이\u00A0\u00A0맛있고\\n  친절해요.  ";

        // when
        JsonNode response = postRating(accessToken, "rating-review-normalize-key", """
                {
                  "restaurantId": %d,
                  "score": 4.0,
                  "review": "%s"
                }
        """.formatted(restaurant.getId(), review));

        // then
        Long ratingId = response.path("content").path("id").asLong();
        assertThat(ratingRepository.findById(ratingId))
                .get()
                .extracting(rating -> rating.getReview())
                .isEqualTo("음식이 맛있고 친절해요.");
    }

    @Test
    @DisplayName("Unicode 공백만 있는 리뷰는 null로 저장한다")
    void createRatingStoresUnicodeWhitespaceOnlyReviewAsNull() throws Exception {
        // given
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "rating-review-unicode-whitespace",
                "리뷰 Unicode 공백 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        String accessToken = loginAndGetAccessToken("rating-review-unicode-whitespace-owner");
        String review = "\u00A0\u00A0";

        // when
        JsonNode response = postRating(accessToken, "rating-review-unicode-whitespace-key", """
                {
                  "restaurantId": %d,
                  "score": 4.0,
                  "review": "%s"
                }
                """.formatted(restaurant.getId(), review));

        // then
        Long ratingId = response.path("content").path("id").asLong();
        assertThat(ratingRepository.findById(ratingId))
                .get()
                .extracting(rating -> rating.getReview())
                .isNull();
    }

    @Test
    @DisplayName("금칙어가 포함된 리뷰 평점 생성은 거부한다")
    void createRatingRejectsProhibitedReview() throws Exception {
        // given
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "rating-review-prohibited-create",
                "리뷰 금칙어 생성 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        String accessToken = loginAndGetAccessToken("rating-review-prohibited-create-owner");

        // when
        mockMvc.perform(post("/api/ratings")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", "rating-review-prohibited-create-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "restaurantId": %d,
                                  "score": 4.0,
                                  "review": "음식이 시발 맛없어요"
                                }
                                """.formatted(restaurant.getId())))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PROHIBITED_REVIEW"));

        assertThat(ratingRepository.count()).isZero();
    }

    @Test
    @DisplayName("금칙어가 포함된 리뷰 평점 수정은 거부하고 기존 리뷰를 유지한다")
    void updateRatingRejectsProhibitedReviewAndKeepsExistingReview() throws Exception {
        // given
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "rating-review-prohibited-update",
                "리뷰 금칙어 수정 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        String accessToken = loginAndGetAccessToken("rating-review-prohibited-update-owner");
        JsonNode created = postRating(accessToken, "rating-review-prohibited-update-key", """
                {
                  "restaurantId": %d,
                  "score": 4.0,
                  "review": "기존 리뷰"
                }
                """.formatted(restaurant.getId()));
        Long ratingId = created.path("content").path("id").asLong();

        // when
        mockMvc.perform(patch("/api/ratings/{ratingId}", ratingId)
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "score": 5.0,
                                  "review": "씨발 맛없어요"
                                }
                                """))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PROHIBITED_REVIEW"));

        assertThat(ratingRepository.findById(ratingId))
                .get()
                .extracting(rating -> rating.getReview())
                .isEqualTo("기존 리뷰");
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

    @Test
    @DisplayName("평점 수정 점수는 범위를 벗어나면 거부한다")
    void updateRatingRejectsInvalidScore() throws Exception {
        // given
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "rating-test-9-score",
                "수정 점수 검증 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        String accessToken = loginAndGetAccessToken("rating-token-9-score");
        String createRequestBody = """
                {
                  "restaurantId": %d,
                  "score": 4.0
                }
                """.formatted(restaurant.getId());

        // when
        JsonNode created = postRating(accessToken, "rating-key-9-score", createRequestBody);
        Long ratingId = created.path("content").path("id").asLong();

        // then
        mockMvc.perform(patch("/api/ratings/{ratingId}", ratingId)
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "score": 4.3,
                                  "review": "소수점"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("존재하지 않는 평점은 수정할 수 없다")
    void updateRatingRejectsMissingRating() throws Exception {
        // given
        String accessToken = loginAndGetAccessToken("rating-token-10-update");

        // when
        mockMvc.perform(patch("/api/ratings/{ratingId}", 999L)
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "score": 4.0,
                                  "review": "없음"
                                }
                                """))
                // then
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("존재하지 않는 평점은 삭제할 수 없다")
    void deleteRatingRejectsMissingRating() throws Exception {
        // given
        String accessToken = loginAndGetAccessToken("rating-token-11-delete");

        // when
        mockMvc.perform(delete("/api/ratings/{ratingId}", 999L)
                        .header("Authorization", "Bearer " + accessToken))
                // then
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("식당별 평점 조회는 내 평점과 친구 평점을 분리해 반환한다")
    void getRestaurantRatingsSeparatesMyRatingAndFriendRatings() throws Exception {
        // given
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "rating-list-restaurant",
                "평점 목록 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        AuthSession owner = loginAndGetSession("rating-list-user-1");
        AuthSession friend = loginAndGetSession("rating-list-user-2");
        AuthSession stranger = loginAndGetSession("rating-list-user-3");

        followRepository.save(new FollowEntity(owner.profileId(), friend.profileId()));
        followRepository.save(new FollowEntity(friend.profileId(), owner.profileId()));

        postRating(owner.accessToken(), "rating-list-restaurant-key-1", """
                {
                  "restaurantId": %d,
                  "score": 4.0
                }
                """.formatted(restaurant.getId()));
        postRating(friend.accessToken(), "rating-list-restaurant-key-2", """
                {
                  "restaurantId": %d,
                  "score": 5.0
                }
                """.formatted(restaurant.getId()));
        postRating(stranger.accessToken(), "rating-list-restaurant-key-3", """
                {
                  "restaurantId": %d,
                  "score": 3.0
                }
                """.formatted(restaurant.getId()));

        // when
        mockMvc.perform(get("/api/ratings/restaurants/{restaurantId}", restaurant.getId())
                        .header("Authorization", "Bearer " + owner.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.restaurantId").value(restaurant.getId().intValue()))
                .andExpect(jsonPath("$.content.restaurantName").value(restaurant.getName()))
                .andExpect(jsonPath("$.content.restaurantCategory").value(restaurant.getCategory()))
                .andExpect(jsonPath("$.content.latitude").value(restaurant.getLatitude()))
                .andExpect(jsonPath("$.content.longitude").value(restaurant.getLongitude()))
                .andExpect(jsonPath("$.content.myRating.profileId").value(owner.profileId().intValue()))
                .andExpect(jsonPath("$.content.myRating.nickname").value(owner.nickname()))
                .andExpect(jsonPath("$.content.myRating.restaurantName").value(restaurant.getName()))
                .andExpect(jsonPath("$.content.myRating.restaurantAddress").value(restaurant.getAddress()))
                .andExpect(jsonPath("$.content.myRating.restaurantCategory").value(restaurant.getCategory()))
                .andExpect(jsonPath("$.content.friendRatings.length()").value(1))
                .andExpect(jsonPath("$.content.friendRatings[0].profileId").value(friend.profileId().intValue()))
                .andExpect(jsonPath("$.content.friendRatings[0].nickname").value(friend.nickname()));
    }

    @Test
    @DisplayName("식당별 평점 조회는 내 평점이 없으면 null로 반환한다")
    void getRestaurantRatingsReturnsNullMyRatingWhenOwnerHasNoRating() throws Exception {
        // given
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "rating-list-restaurant-null",
                "평점 없는 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        AuthSession owner = loginAndGetSession("rating-list-user-null-1");
        AuthSession friend = loginAndGetSession("rating-list-user-null-2");

        followRepository.save(new FollowEntity(owner.profileId(), friend.profileId()));
        followRepository.save(new FollowEntity(friend.profileId(), owner.profileId()));

        postRating(friend.accessToken(), "rating-list-restaurant-null-key-1", """
                {
                  "restaurantId": %d,
                  "score": 4.5
                }
                """.formatted(restaurant.getId()));

        // when
        mockMvc.perform(get("/api/ratings/restaurants/{restaurantId}", restaurant.getId())
                        .header("Authorization", "Bearer " + owner.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.myRating").value(nullValue()))
                .andExpect(jsonPath("$.content.restaurantId").value(restaurant.getId().intValue()))
                .andExpect(jsonPath("$.content.restaurantName").value(restaurant.getName()))
                .andExpect(jsonPath("$.content.restaurantCategory").value(restaurant.getCategory()))
                .andExpect(jsonPath("$.content.latitude").value(restaurant.getLatitude()))
                .andExpect(jsonPath("$.content.longitude").value(restaurant.getLongitude()))
                .andExpect(jsonPath("$.content.friendRatings.length()").value(1))
                .andExpect(jsonPath("$.content.friendRatings[0].profileId").value(friend.profileId().intValue()))
                .andExpect(jsonPath("$.content.friendRatings[0].nickname").value(friend.nickname()));
    }

    @Test
    @DisplayName("식당별 평점 조회는 정지된 친구 평점을 제외한다")
    void getRestaurantRatingsExcludesSuspendedFriendRatings() throws Exception {
        // given
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "rating-list-restaurant-suspended",
                "정지 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        AuthSession owner = loginAndSession("rating-list-suspended-owner");
        AuthSession friend = loginAndSession("rating-list-suspended-friend");

        followRepository.save(new FollowEntity(owner.profileId(), friend.profileId()));
        followRepository.save(new FollowEntity(friend.profileId(), owner.profileId()));

        postRating(owner.accessToken(), "rating-list-restaurant-suspended-key-1", """
                {
                  "restaurantId": %d,
                  "score": 4.0
                }
                """.formatted(restaurant.getId()));
        postRating(friend.accessToken(), "rating-list-restaurant-suspended-key-2", """
                {
                  "restaurantId": %d,
                  "score": 5.0
                }
                """.formatted(restaurant.getId()));

        mockMvc.perform(patch("/api/admin/profiles/{profileId}/suspend", friend.profileId())
                        .with(AdminTestSession.login(mockMvc, objectMapper)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        // when
        mockMvc.perform(get("/api/ratings/restaurants/{restaurantId}", restaurant.getId())
                        .header("Authorization", "Bearer " + owner.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.myRating.profileId").value(owner.profileId().intValue()))
                .andExpect(jsonPath("$.content.friendRatings.length()").value(0));
    }

    @Test
    @DisplayName("지도 영역 평점 조회는 bbox와 limit을 반영해 식당 단위로 반환한다")
    void getMapRatingsReturnsRestaurantPinsByViewport() throws Exception {
        // given
        RestaurantEntity ownerRestaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "map-rating-1",
                "내 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        RestaurantEntity friendRestaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "map-rating-2",
                "친구 식당",
                "양식",
                "서울",
                37.5670,
                126.9790
        ));
        RestaurantEntity mineRestaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "map-rating-3",
                "내 또 다른 식당",
                "일식",
                "서울",
                37.5680,
                126.9800
        ));
        RestaurantEntity strangerRestaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "map-rating-4",
                "남의 식당",
                "중식",
                "서울",
                37.5690,
                126.9810
        ));
        AuthSession owner = loginAndGetSession("map-rating-owner");
        AuthSession friend = loginAndGetSession("map-rating-friend");
        AuthSession stranger = loginAndGetSession("map-rating-stranger");

        followRepository.save(new FollowEntity(owner.profileId(), friend.profileId()));
        followRepository.save(new FollowEntity(friend.profileId(), owner.profileId()));

        postRating(owner.accessToken(), "map-rating-key-1", """
                {
                  "restaurantId": %d,
                  "score": 4.0
                }
                """.formatted(ownerRestaurant.getId()));
        postRating(friend.accessToken(), "map-rating-key-2", """
                {
                  "restaurantId": %d,
                  "score": 5.0
                }
                """.formatted(ownerRestaurant.getId()));
        postRating(friend.accessToken(), "map-rating-key-3", """
                {
                  "restaurantId": %d,
                  "score": 5.0
                }
                """.formatted(friendRestaurant.getId()));
        postRating(owner.accessToken(), "map-rating-key-4", """
                {
                  "restaurantId": %d,
                  "score": 4.5
                }
                """.formatted(mineRestaurant.getId()));
        postRating(stranger.accessToken(), "map-rating-key-5", """
                {
                  "restaurantId": %d,
                  "score": 5.0
                }
                """.formatted(strangerRestaurant.getId()));

        // when
        String bbox = "126.9700,37.5600,126.9900,37.5800";
        mockMvc.perform(get("/api/map/ratings")
                        .header("Authorization", "Bearer " + owner.accessToken())
                        .param("bbox", bbox)
                        .param("limit", "2"))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.items.length()").value(2))
                .andExpect(jsonPath("$.content.items[0].restaurantId").value(ownerRestaurant.getId().intValue()))
                .andExpect(jsonPath("$.content.items[0].name").value(ownerRestaurant.getName()))
                .andExpect(jsonPath("$.content.items[0].category").value(ownerRestaurant.getCategory()))
                .andExpect(jsonPath("$.content.items[0].regionKey").value("서울특별시"))
                .andExpect(jsonPath("$.content.items[0].averageScore").value(4.5))
                .andExpect(jsonPath("$.content.items[1].restaurantId").value(friendRestaurant.getId().intValue()))
                .andExpect(jsonPath("$.content.items[1].name").value(friendRestaurant.getName()))
                .andExpect(jsonPath("$.content.items[1].category").value(friendRestaurant.getCategory()))
                .andExpect(jsonPath("$.content.items[1].averageScore").value(5.0))
                .andExpect(jsonPath("$.content.nextCursor").value(friendRestaurant.getId().intValue()))
                .andExpect(jsonPath("$.content.hasNext").value(true));

        mockMvc.perform(get("/api/map/ratings")
                        .header("Authorization", "Bearer " + owner.accessToken())
                        .param("bbox", bbox)
                        .param("cursor", String.valueOf(friendRestaurant.getId()))
                        .param("limit", "2"))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.items.length()").value(1))
                .andExpect(jsonPath("$.content.items[0].restaurantId").value(mineRestaurant.getId().intValue()))
                .andExpect(jsonPath("$.content.items[0].averageScore").value(4.5))
                .andExpect(jsonPath("$.content.nextCursor").value(nullValue()));
    }

    @Test
    @DisplayName("지도 영역 평점 조회는 정지된 친구 평점을 제외한다")
    void getMapRatingsExcludesSuspendedFriendRatings() throws Exception {
        // given
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "map-rating-suspended-restaurant",
                "정지 지도 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        AuthSession owner = loginAndSession("map-rating-suspended-owner");
        AuthSession friend = loginAndSession("map-rating-suspended-friend");

        followRepository.save(new FollowEntity(owner.profileId(), friend.profileId()));
        followRepository.save(new FollowEntity(friend.profileId(), owner.profileId()));

        postRating(owner.accessToken(), "map-rating-suspended-key-1", """
                {
                  "restaurantId": %d,
                  "score": 4.0
                }
                """.formatted(restaurant.getId()));
        postRating(friend.accessToken(), "map-rating-suspended-key-2", """
                {
                  "restaurantId": %d,
                  "score": 5.0
                }
                """.formatted(restaurant.getId()));

        mockMvc.perform(patch("/api/admin/profiles/{profileId}/suspend", friend.profileId())
                        .with(AdminTestSession.login(mockMvc, objectMapper)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        // when
        mockMvc.perform(get("/api/map/ratings")
                        .header("Authorization", "Bearer " + owner.accessToken())
                        .param("bbox", "126.9700,37.5600,126.9900,37.5800")
                        .param("limit", "10"))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.items.length()").value(1))
                .andExpect(jsonPath("$.content.items[0].restaurantId").value(restaurant.getId().intValue()))
                .andExpect(jsonPath("$.content.items[0].averageScore").value(4.0));
    }

    @Test
    @DisplayName("지도 영역 평점 조회는 bbox 내의 내 평점과 친구 평점을 모두 반환한다")
    void getMapRatingsReturnsVisibleRatingsInViewport() throws Exception {
        // given
        RestaurantEntity ownerRestaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "map-rating-mine-1",
                "내 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        RestaurantEntity friendRestaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "map-rating-mine-2",
                "친구 식당",
                "양식",
                "서울",
                37.5670,
                126.9790
        ));
        AuthSession owner = loginAndGetSession("map-rating-mine-owner");
        AuthSession friend = loginAndGetSession("map-rating-mine-friend");

        followRepository.save(new FollowEntity(owner.profileId(), friend.profileId()));
        followRepository.save(new FollowEntity(friend.profileId(), owner.profileId()));

        postRating(owner.accessToken(), "map-rating-mine-key-1", """
                {
                  "restaurantId": %d,
                  "score": 4.0
                }
                """.formatted(ownerRestaurant.getId()));
        postRating(friend.accessToken(), "map-rating-mine-key-2", """
                {
                  "restaurantId": %d,
                  "score": 5.0
                }
                """.formatted(friendRestaurant.getId()));

        // when
        mockMvc.perform(get("/api/map/ratings")
                        .header("Authorization", "Bearer " + owner.accessToken())
                        .param("bbox", "126.9700,37.5600,126.9900,37.5800")
                        .param("limit", "10"))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.items.length()").value(2))
                .andExpect(jsonPath("$.content.items[0].restaurantId").value(ownerRestaurant.getId().intValue()))
                .andExpect(jsonPath("$.content.items[0].averageScore").value(4.0))
                .andExpect(jsonPath("$.content.items[1].restaurantId").value(friendRestaurant.getId().intValue()))
                .andExpect(jsonPath("$.content.items[1].averageScore").value(5.0));
    }

    @Test
    @DisplayName("지도 영역 평점 조회는 regionKey를 함께 반환한다")
    void getMapRatingsReturnsRegionKey() throws Exception {
        // given
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "map-rating-region-1",
                "행정동 식당",
                "한식",
                "부산 남구 용소로 34번길 17",
                "부산 남구 대연동 123-4",
                35.1532,
                129.1187
        ));
        AuthSession owner = loginAndGetSession("map-rating-region-owner");
        postRating(owner.accessToken(), "map-rating-region-key-1", """
                {
                  "restaurantId": %d,
                  "score": 4.5
                }
                """.formatted(restaurant.getId()));

        // when
        mockMvc.perform(get("/api/map/ratings")
                        .header("Authorization", "Bearer " + owner.accessToken())
                        .param("bbox", "129.1100,35.1500,129.1300,35.1600")
                        .param("limit", "10"))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.items.length()").value(1))
                .andExpect(jsonPath("$.content.items[0].name").value(restaurant.getName()))
                .andExpect(jsonPath("$.content.items[0].category").value(restaurant.getCategory()))
                .andExpect(jsonPath("$.content.items[0].regionKey").value("부산광역시 > 남구 > 대연동"));
    }

    @Test
    @DisplayName("지도 영역 평점 조회는 카테고리로 필터링한다")
    void getMapRatingsFiltersByCategory() throws Exception {
        // given
        RestaurantEntity lunchRestaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "map-rating-category-1",
                "카테고리 식당 1",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        RestaurantEntity cafeRestaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "map-rating-category-2",
                "카테고리 식당 2",
                "카페",
                "서울",
                37.5670,
                126.9790
        ));
        AuthSession owner = loginAndGetSession("map-rating-category-owner");

        postRating(owner.accessToken(), "map-rating-category-key-1", """
                {
                  "restaurantId": %d,
                  "score": 4.0
                }
                """.formatted(lunchRestaurant.getId()));
        postRating(owner.accessToken(), "map-rating-category-key-2", """
                {
                  "restaurantId": %d,
                  "score": 3.5
                }
                """.formatted(cafeRestaurant.getId()));

        // when
        mockMvc.perform(get("/api/map/ratings")
                        .header("Authorization", "Bearer " + owner.accessToken())
                        .param("bbox", "126.9700,37.5600,126.9900,37.5800")
                        .param("category", "한식")
                        .param("limit", "10"))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.items.length()").value(1))
                .andExpect(jsonPath("$.content.items[0].restaurantId").value(lunchRestaurant.getId().intValue()))
                .andExpect(jsonPath("$.content.items[0].category").value("한식"));
    }

    @Test
    @DisplayName("지도 영역 평점 조회는 도 약칭도 canonical regionKey로 정규화한다")
    void getMapRatingsNormalizesProvinceAbbreviation() throws Exception {
        // given
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "map-rating-region-2",
                "약칭 식당",
                "한식",
                "경기 성남시 분당구 판교역로 166",
                "경기 성남시 분당구 삼평동 123-4",
                37.4020,
                127.1086
        ));
        AuthSession owner = loginAndGetSession("map-rating-region-owner-2");
        postRating(owner.accessToken(), "map-rating-region-key-2", """
                {
                  "restaurantId": %d,
                  "score": 4.0
                }
                """.formatted(restaurant.getId()));

        // when
        mockMvc.perform(get("/api/map/ratings")
                        .header("Authorization", "Bearer " + owner.accessToken())
                        .param("bbox", "127.1000,37.4000,127.1200,37.4100")
                        .param("limit", "10"))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.items.length()").value(1))
                .andExpect(jsonPath("$.content.items[0].regionKey").value("경기도 > 성남시 > 삼평동"));
    }

    @Test
    @DisplayName("지도 영역 평점 조회는 잘못된 bbox를 거부한다")
    void getMapRatingsRejectsMalformedBbox() throws Exception {
        // given
        AuthSession owner = loginAndGetSession("map-rating-invalid-owner");

        // when
        mockMvc.perform(get("/api/map/ratings")
                        .header("Authorization", "Bearer " + owner.accessToken())
                        .param("bbox", "126.9700,37.5800,126.9900,37.5600")
                        .param("limit", "10"))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("지도 영역 평점 조회는 범위를 벗어난 bbox를 거부한다")
    void getMapRatingsRejectsOutOfRangeBbox() throws Exception {
        // given
        AuthSession owner = loginAndGetSession("map-rating-oob-owner");

        // when
        mockMvc.perform(get("/api/map/ratings")
                        .header("Authorization", "Bearer " + owner.accessToken())
                        .param("bbox", "200,100,300,150")
                        .param("limit", "10"))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("지도 영역 평점 조회는 NaN bbox를 거부한다")
    void getMapRatingsRejectsNaNBbox() throws Exception {
        // given
        AuthSession owner = loginAndGetSession("map-rating-nan-owner");

        // when
        mockMvc.perform(get("/api/map/ratings")
                        .header("Authorization", "Bearer " + owner.accessToken())
                        .param("bbox", "NaN,37.5600,126.9900,37.5800")
                        .param("limit", "10"))
                // then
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
                .andReturn()
                .getResponse()
                .getContentAsString();

        return objectMapper.readTree(responseBody);
    }

    private String loginAndGetAccessToken(String externalToken) throws Exception {
        return loginAndGetSession(externalToken).accessToken();
    }

    private AuthSession loginAndSession(String externalToken) throws Exception {
        SocialLoginRequest request = new SocialLoginRequest(AuthProvider.KAKAO, externalToken);
        String responseBody = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode root = objectMapper.readTree(responseBody);
        JsonNode content = root.path("content");
        return new AuthSession(
                content.path("profile").path("id").asLong(),
                content.path("accessToken").asText(),
                content.path("profile").path("nickname").asText()
        );
    }

    private AuthSession loginAndGetSession(String externalToken) throws Exception {
        return loginAndSession(externalToken);
    }

    private record AuthSession(Long profileId, String accessToken, String nickname) {
    }
}
