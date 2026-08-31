package com.matstar.feed;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.login.domain.AuthProvider;
import com.matstar.auth.login.dto.SocialLoginRequest;
import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.friend.entity.BlockEntity;
import com.matstar.friend.entity.FollowEntity;
import com.matstar.friend.repository.BlockRepository;
import com.matstar.friend.repository.FollowRepository;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("통합 평점 피드 컨트롤러")
class RatingFeedControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private RestaurantRepository restaurantRepository;

    @Autowired
    private FollowRepository followRepository;

    @Autowired
    private BlockRepository blockRepository;

    @BeforeEach
    void setUp() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    @Test
    @DisplayName("내 평점과 친구 평점을 생성 시각 최신순 커서 페이지로 조회한다")
    void getFeedReturnsMineAndFriendRatingsInCreatedAtOrderWithCursor() throws Exception {
        // given
        AuthSession viewer = loginAndGetSession("unified-feed-viewer");
        AuthSession friend = loginAndGetSession("unified-feed-friend");
        createFollow(viewer.profileId(), friend.profileId());
        RestaurantEntity firstRestaurant = saveRestaurant("unified-feed-restaurant-1", "첫 번째 식당");
        RestaurantEntity secondRestaurant = saveRestaurant("unified-feed-restaurant-2", "두 번째 식당");
        RestaurantEntity thirdRestaurant = saveRestaurant("unified-feed-restaurant-3", "세 번째 식당");
        postRating(viewer.accessToken(), "unified-feed-key-1", firstRestaurant.getId(), "내 첫 번째 평점");
        postRating(friend.accessToken(), "unified-feed-key-2", secondRestaurant.getId(), "친구 평점");
        postRating(viewer.accessToken(), "unified-feed-key-3", thirdRestaurant.getId(), "내 최신 평점");

        // when
        String firstPageBody = mockMvc.perform(get("/api/feed")
                        .header("Authorization", "Bearer " + viewer.accessToken())
                        .param("size", "2"))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.items.length()").value(2))
                .andExpect(jsonPath("$.content.items[0].id").isNumber())
                .andExpect(jsonPath("$.content.items[0].isMine").value(true))
                .andExpect(jsonPath("$.content.items[0].actor.id").value(viewer.profileId().intValue()))
                .andExpect(jsonPath("$.content.items[0].restaurant.id").value(thirdRestaurant.getId().intValue()))
                .andExpect(jsonPath("$.content.items[0].visitedAt").exists())
                .andExpect(jsonPath("$.content.items[0].createdAt").exists())
                .andExpect(jsonPath("$.content.items[0].updatedAt").exists())
                .andExpect(jsonPath("$.content.items[1].isMine").value(false))
                .andExpect(jsonPath("$.content.items[1].actor.id").value(friend.profileId().intValue()))
                .andExpect(jsonPath("$.content.items[1].restaurant.id").value(secondRestaurant.getId().intValue()))
                .andExpect(jsonPath("$.content.hasNext").value(true))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String nextCursor = objectMapper.readTree(firstPageBody).path("content").path("nextCursor").asText();

        mockMvc.perform(get("/api/feed")
                        .header("Authorization", "Bearer " + viewer.accessToken())
                        .param("size", "2")
                        .param("cursor", nextCursor))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.items.length()").value(1))
                .andExpect(jsonPath("$.content.items[0].isMine").value(true))
                .andExpect(jsonPath("$.content.items[0].restaurant.id").value(firstRestaurant.getId().intValue()))
                .andExpect(jsonPath("$.content.hasNext").value(false))
                .andExpect(jsonPath("$.content.nextCursor").isEmpty());
    }

    @Test
    @DisplayName("통합 피드에서 차단, 정지, 연결 해제된 친구의 평점을 제외한다")
    void getFeedExcludesBlockedSuspendedAndDisconnectedFriendRatings() throws Exception {
        // given
        AuthSession viewer = loginAndGetSession("unified-feed-filter-viewer");
        AuthSession visibleFriend = loginAndGetSession("unified-feed-visible-friend");
        AuthSession blockedFriend = loginAndGetSession("unified-feed-blocked-friend");
        AuthSession suspendedFriend = loginAndGetSession("unified-feed-suspended-friend");
        AuthSession disconnectedFriend = loginAndGetSession("unified-feed-disconnected-friend");
        createFollow(viewer.profileId(), visibleFriend.profileId());
        createFollow(viewer.profileId(), blockedFriend.profileId());
        createFollow(viewer.profileId(), suspendedFriend.profileId());
        createFollow(viewer.profileId(), disconnectedFriend.profileId());
        mockMvc.perform(delete("/api/follows/{friendProfileId}", disconnectedFriend.profileId())
                        .header("Authorization", "Bearer " + viewer.accessToken()))
                .andExpect(status().isOk());
        blockRepository.save(new BlockEntity(viewer.profileId(), blockedFriend.profileId()));

        RestaurantEntity myRestaurant = saveRestaurant("unified-feed-filter-restaurant-1", "내 식당");
        RestaurantEntity visibleRestaurant = saveRestaurant("unified-feed-filter-restaurant-2", "노출 식당");
        RestaurantEntity blockedRestaurant = saveRestaurant("unified-feed-filter-restaurant-3", "차단 식당");
        RestaurantEntity suspendedRestaurant = saveRestaurant("unified-feed-filter-restaurant-4", "정지 식당");
        RestaurantEntity disconnectedRestaurant = saveRestaurant("unified-feed-filter-restaurant-5", "연결 해제 식당");
        postRating(viewer.accessToken(), "unified-feed-filter-key-1", myRestaurant.getId(), "내 평점");
        postRating(visibleFriend.accessToken(), "unified-feed-filter-key-2", visibleRestaurant.getId(), "노출 평점");
        postRating(blockedFriend.accessToken(), "unified-feed-filter-key-3", blockedRestaurant.getId(), "차단 평점");
        postRating(suspendedFriend.accessToken(), "unified-feed-filter-key-4", suspendedRestaurant.getId(), "정지 평점");
        postRating(disconnectedFriend.accessToken(), "unified-feed-filter-key-5", disconnectedRestaurant.getId(), "연결 해제 평점");
        suspendProfile(suspendedFriend.profileId());

        // when
        mockMvc.perform(get("/api/feed")
                        .header("Authorization", "Bearer " + viewer.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.items.length()").value(2))
                .andExpect(jsonPath("$.content.items[?(@.restaurant.id == %d)]", myRestaurant.getId()).exists())
                .andExpect(jsonPath("$.content.items[?(@.restaurant.id == %d)]", visibleRestaurant.getId()).exists())
                .andExpect(jsonPath("$.content.items[?(@.restaurant.id == %d)]", blockedRestaurant.getId()).isEmpty())
                .andExpect(jsonPath("$.content.items[?(@.restaurant.id == %d)]", suspendedRestaurant.getId()).isEmpty())
                .andExpect(jsonPath("$.content.items[?(@.restaurant.id == %d)]", disconnectedRestaurant.getId()).isEmpty());
    }

    @Test
    @DisplayName("잘못된 피드 커서는 400을 반환한다")
    void getFeedRejectsInvalidCursor() throws Exception {
        // given
        AuthSession viewer = loginAndGetSession("unified-feed-invalid-cursor-viewer");

        // when
        mockMvc.perform(get("/api/feed")
                        .header("Authorization", "Bearer " + viewer.accessToken())
                        .param("cursor", "invalid-cursor"))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    private void createFollow(Long profileId, Long friendProfileId) {
        followRepository.save(new FollowEntity(profileId, friendProfileId));
    }

    private void suspendProfile(Long profileId) {
        ProfileEntity profile = profileRepository.findById(profileId).orElseThrow();
        profile.suspend();
        profileRepository.save(profile);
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

    private void postRating(String accessToken, String idempotencyKey, Long restaurantId, String review) throws Exception {
        mockMvc.perform(post("/api/ratings")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "restaurantId": %d,
                                  "score": 4.5,
                                  "review": "%s"
                                }
                                """.formatted(restaurantId, review)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));
    }

    private AuthSession loginAndGetSession(String externalToken) throws Exception {
        String responseBody = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SocialLoginRequest(
                                AuthProvider.KAKAO,
                                "kakao-token-" + externalToken
                        ))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        JsonNode content = objectMapper.readTree(responseBody).path("content");
        return new AuthSession(content.path("accessToken").asText(), content.path("profile").path("id").asLong());
    }

    private record AuthSession(String accessToken, Long profileId) {
    }
}
