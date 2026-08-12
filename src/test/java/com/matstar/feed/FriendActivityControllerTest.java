package com.matstar.feed;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.login.domain.AuthProvider;
import com.matstar.auth.login.dto.SocialLoginRequest;
import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.feed.entity.FriendActivityEntity;
import com.matstar.feed.repository.FriendActivityRepository;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("친구 활동 피드 컨트롤러")
class FriendActivityControllerTest {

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

    @Autowired
    private FriendActivityRepository friendActivityRepository;

    @BeforeEach
    void setUp() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    @Test
    @DisplayName("친구 활동은 평점과 친구 연결을 최신순 커서 페이지로 조회한다")
    void getFriendActivitiesReturnsRatingAndConnectionActivitiesWithCursor() throws Exception {
        // given
        AuthSession viewer = loginAndGetSession("feed-viewer");
        AuthSession friend = loginAndGetSession("feed-friend");
        connectFriends(viewer, friend);
        RestaurantEntity firstRestaurant = saveRestaurant("feed-restaurant-1", "첫 번째 활동 식당");
        RestaurantEntity secondRestaurant = saveRestaurant("feed-restaurant-2", "두 번째 활동 식당");
        postRating(friend.accessToken(), "feed-rating-key-1", firstRestaurant.getId(), "첫 번째 평점");
        postRating(friend.accessToken(), "feed-rating-key-2", secondRestaurant.getId(), "두 번째 평점");

        // when
        String firstPageBody = mockMvc.perform(get("/api/feed/friends")
                        .header("Authorization", "Bearer " + viewer.accessToken())
                        .param("limit", "2"))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.items.length()").value(2))
                .andExpect(jsonPath("$.content.items[0].type").value("RATING_CREATED"))
                .andExpect(jsonPath("$.content.items[0].actor.id").value(friend.profileId().intValue()))
                .andExpect(jsonPath("$.content.items[0].restaurant.id").value(secondRestaurant.getId().intValue()))
                .andExpect(jsonPath("$.content.items[0].score").value(4.5))
                .andExpect(jsonPath("$.content.items[0].review").value("두 번째 평점"))
                .andExpect(jsonPath("$.content.items[1].type").value("RATING_CREATED"))
                .andExpect(jsonPath("$.content.hasNext").value(true))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String nextCursor = objectMapper.readTree(firstPageBody).path("content").path("nextCursor").asText();

        mockMvc.perform(get("/api/feed/friends")
                        .header("Authorization", "Bearer " + viewer.accessToken())
                        .param("limit", "2")
                        .param("cursor", nextCursor))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.items.length()").value(1))
                .andExpect(jsonPath("$.content.items[0].type").value("FRIEND_CONNECTED"))
                .andExpect(jsonPath("$.content.items[0].actor.id").value(friend.profileId().intValue()))
                .andExpect(jsonPath("$.content.items[0].restaurant").isEmpty())
                .andExpect(jsonPath("$.content.items[0].score").isEmpty())
                .andExpect(jsonPath("$.content.items[0].review").isEmpty())
                .andExpect(jsonPath("$.content.hasNext").value(false))
                .andExpect(jsonPath("$.content.nextCursor").isEmpty());

        assertThat(friendActivityRepository.count()).isEqualTo(3);
    }

    @Test
    @DisplayName("친구 활동은 차단되거나 정지된 프로필을 제외한다")
    void getFriendActivitiesExcludesBlockedAndSuspendedProfiles() throws Exception {
        // given
        AuthSession viewer = loginAndGetSession("feed-filter-viewer");
        AuthSession visibleFriend = loginAndGetSession("feed-filter-visible");
        AuthSession blockedFriend = loginAndGetSession("feed-filter-blocked");
        AuthSession suspendedFriend = loginAndGetSession("feed-filter-suspended");
        createFollow(viewer.profileId(), visibleFriend.profileId());
        createFollow(viewer.profileId(), blockedFriend.profileId());
        createFollow(viewer.profileId(), suspendedFriend.profileId());
        friendActivityRepository.save(FriendActivityEntity.friendConnected(loadProfile(visibleFriend.profileId())));
        friendActivityRepository.save(FriendActivityEntity.friendConnected(loadProfile(blockedFriend.profileId())));
        friendActivityRepository.save(FriendActivityEntity.friendConnected(loadProfile(suspendedFriend.profileId())));
        blockRepository.save(new BlockEntity(viewer.profileId(), blockedFriend.profileId()));

        ProfileEntity suspendedProfile = loadProfile(suspendedFriend.profileId());
        suspendedProfile.suspend();
        profileRepository.save(suspendedProfile);

        // when
        mockMvc.perform(get("/api/feed/friends")
                        .header("Authorization", "Bearer " + viewer.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.items.length()").value(1))
                .andExpect(jsonPath("$.content.items[0].actor.id").value(visibleFriend.profileId().intValue()));
    }

    private void connectFriends(AuthSession inviter, AuthSession accepter) throws Exception {
        String responseBody = mockMvc.perform(post("/api/invites")
                        .header("Authorization", "Bearer " + inviter.accessToken()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String token = objectMapper.readTree(responseBody).path("content").path("token").asText();

        mockMvc.perform(post("/api/invites/{token}/accept", token)
                        .header("Authorization", "Bearer " + accepter.accessToken()))
                .andExpect(status().isOk());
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

    private void createFollow(Long profileId, Long friendProfileId) {
        followRepository.save(new FollowEntity(profileId, friendProfileId));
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

    private ProfileEntity loadProfile(Long profileId) {
        return profileRepository.findById(profileId).orElseThrow();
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
