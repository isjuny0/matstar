package com.matstar.friend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.login.dto.SocialLoginRequest;
import com.matstar.auth.login.domain.AuthProvider;
import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.auth.identity.repository.AuthIdentityRepository;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.friend.repository.BlockRepository;
import com.matstar.friend.repository.FollowRepository;
import com.matstar.friend.repository.InviteLinkRepository;
import com.matstar.rating.repository.IdempotencyRecordRepository;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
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
import com.matstar.support.TestDatabaseCleaner;
import com.matstar.support.AdminTestSession;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("차단 컨트롤러")
class BlockControllerTest {

    private static final String ADMIN_TOKEN = "test-admin-token";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private AuthIdentityRepository authIdentityRepository;

    @Autowired
    private InviteLinkRepository inviteLinkRepository;

    @Autowired
    private FollowRepository followRepository;

    @Autowired
    private BlockRepository blockRepository;

    @Autowired
    private RatingRepository ratingRepository;

    @Autowired
    private IdempotencyRecordRepository idempotencyRecordRepository;

    @Autowired
    private RestaurantRepository restaurantRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    @Test
    @DisplayName("차단하면 친구 관계가 삭제되고 다시 수락할 수 없다")
    void blockUserRemovesFriendRelationAndPreventsInviteAcceptance() throws Exception {
        // given
        AuthSession blocker = loginAndGetSession("friend-blocker-token");
        AuthSession blocked = loginAndGetSession("friend-blocked-token");
        String inviteToken = createInviteToken(blocker.accessToken());

        mockMvc.perform(post("/api/invites/{token}/accept", inviteToken)
                        .header("Authorization", "Bearer " + blocked.accessToken()))
                .andExpect(status().isOk());

        // when
        mockMvc.perform(post("/api/blocks/{userId}", blocked.profileId())
                        .header("Authorization", "Bearer " + blocker.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        assertThat(followRepository.count()).isZero();
        assertThat(blockRepository.existsByBlockerIdAndBlockedId(blocker.profileId(), blocked.profileId())).isTrue();

        mockMvc.perform(post("/api/invites/{token}/accept", inviteToken)
                        .header("Authorization", "Bearer " + blocked.accessToken()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("차단 해제하면 차단 관계가 삭제된다")
    void unblockUserRemovesBlockRelation() throws Exception {
        // given
        AuthSession blocker = loginAndGetSession("friend-block-unblock-token");
        AuthSession blocked = loginAndGetSession("friend-block-unblock-target");

        mockMvc.perform(post("/api/blocks/{userId}", blocked.profileId())
                        .header("Authorization", "Bearer " + blocker.accessToken()))
                .andExpect(status().isOk());

        // when
        mockMvc.perform(delete("/api/blocks/{userId}", blocked.profileId())
                        .header("Authorization", "Bearer " + blocker.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        assertThat(blockRepository.existsByBlockerIdAndBlockedId(blocker.profileId(), blocked.profileId())).isFalse();
    }

    @Test
    @DisplayName("차단 목록을 조회하면 차단한 프로필이 최신순으로 반환된다")
    void getBlockedProfilesReturnsBlockedProfilesInDescendingOrder() throws Exception {
        // given
        AuthSession blocker = loginAndGetSession("friend-block-list-owner");
        AuthSession firstBlocked = loginAndGetSession("friend-block-list-target-1");
        AuthSession secondBlocked = loginAndGetSession("friend-block-list-target-2");

        mockMvc.perform(post("/api/blocks/{userId}", firstBlocked.profileId())
                        .header("Authorization", "Bearer " + blocker.accessToken()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/blocks/{userId}", secondBlocked.profileId())
                        .header("Authorization", "Bearer " + blocker.accessToken()))
                .andExpect(status().isOk());

        // when
        mockMvc.perform(get("/api/blocks")
                        .header("Authorization", "Bearer " + blocker.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").value(secondBlocked.profileId().intValue()))
                .andExpect(jsonPath("$.content[1].id").value(firstBlocked.profileId().intValue()));
    }

    @Test
    @DisplayName("차단 목록은 정지된 프로필을 제외한다")
    void getBlockedProfilesExcludesSuspendedProfiles() throws Exception {
        // given
        AuthSession blocker = loginAndGetSession("friend-block-list-suspended-owner");
        AuthSession activeBlocked = loginAndGetSession("friend-block-list-suspended-target-1");
        AuthSession suspendedBlocked = loginAndGetSession("friend-block-list-suspended-target-2");

        mockMvc.perform(post("/api/blocks/{userId}", activeBlocked.profileId())
                        .header("Authorization", "Bearer " + blocker.accessToken()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/blocks/{userId}", suspendedBlocked.profileId())
                        .header("Authorization", "Bearer " + blocker.accessToken()))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/admin/profiles/{profileId}/suspend", suspendedBlocked.profileId())
                        .cookie(AdminTestSession.login(mockMvc, objectMapper)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        // when
        mockMvc.perform(get("/api/blocks")
                        .header("Authorization", "Bearer " + blocker.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(activeBlocked.profileId().intValue()));
    }

    @Test
    @DisplayName("차단 목록이 없으면 빈 배열을 반환한다")
    void getBlockedProfilesReturnsEmptyListWhenNoBlocksExist() throws Exception {
        // given
        AuthSession blocker = loginAndGetSession("friend-block-list-empty-owner");

        // when
        mockMvc.perform(get("/api/blocks")
                        .header("Authorization", "Bearer " + blocker.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.length()").value(0));
    }

    @Test
    @DisplayName("차단된 사용자의 평점은 식당 목록과 지도 핀에서 보이지 않는다")
    void blockHidesBlockedRatingsFromRestaurantAndMapQueries() throws Exception {
        // given
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "block-restaurant-1",
                "차단 검증 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        AuthSession blocker = loginAndGetSession("friend-block-view-owner");
        AuthSession blocked = loginAndGetSession("friend-block-view-target");
        String inviteToken = createInviteToken(blocker.accessToken());

        mockMvc.perform(post("/api/invites/{token}/accept", inviteToken)
                        .header("Authorization", "Bearer " + blocked.accessToken()))
                .andExpect(status().isOk());

        ratingRepository.save(new com.matstar.rating.entity.RatingEntity(
                profileRepository.findById(blocker.profileId()).orElseThrow(),
                restaurant,
                BigDecimal.valueOf(4.0),
                "내 평점",
                Instant.now()
        ));
        ratingRepository.save(new com.matstar.rating.entity.RatingEntity(
                profileRepository.findById(blocked.profileId()).orElseThrow(),
                restaurant,
                BigDecimal.valueOf(5.0),
                "차단 대상 평점",
                Instant.now()
        ));

        mockMvc.perform(post("/api/blocks/{userId}", blocked.profileId())
                        .header("Authorization", "Bearer " + blocker.accessToken()))
                .andExpect(status().isOk());

        // when
        mockMvc.perform(get("/api/ratings/restaurants/{restaurantId}", restaurant.getId())
                        .header("Authorization", "Bearer " + blocker.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.myRating.profileId").value(blocker.profileId().intValue()))
                .andExpect(jsonPath("$.content.friendRatings.length()").value(0));

        mockMvc.perform(get("/api/map/ratings")
                        .header("Authorization", "Bearer " + blocker.accessToken())
                        .param("bbox", "126.9700,37.5600,126.9900,37.5800")
                        .param("limit", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.items.length()").value(1))
                .andExpect(jsonPath("$.content.items[0].restaurantId").value(restaurant.getId().intValue()))
                .andExpect(jsonPath("$.content.items[0].name").value(restaurant.getName()))
                .andExpect(jsonPath("$.content.items[0].category").value(restaurant.getCategory()))
                .andExpect(jsonPath("$.content.items[0].averageScore").value(4.0));
    }

    @Test
    @DisplayName("차단과 차단 해제가 동시에 들어와도 관계가 깨지지 않는다")
    void blockAndUnblockConcurrentlyKeepConsistentState() throws Exception {
        // given
        AuthSession blocker = loginAndGetSession("friend-block-race-owner");
        AuthSession blocked = loginAndGetSession("friend-block-race-target");

        mockMvc.perform(post("/api/blocks/{userId}", blocked.profileId())
                        .header("Authorization", "Bearer " + blocker.accessToken()))
                .andExpect(status().isOk());

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch startGate = new CountDownLatch(1);

        try {
            Future<Void> block = executor.submit(() -> {
                startGate.await(5, TimeUnit.SECONDS);
                mockMvc.perform(post("/api/blocks/{userId}", blocked.profileId())
                                .header("Authorization", "Bearer " + blocker.accessToken()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.code").value("SUCCESS"));
                return null;
            });

            Future<Void> unblock = executor.submit(() -> {
                startGate.await(5, TimeUnit.SECONDS);
                mockMvc.perform(delete("/api/blocks/{userId}", blocked.profileId())
                                .header("Authorization", "Bearer " + blocker.accessToken()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.code").value("SUCCESS"));
                return null;
            });

            startGate.countDown();
            block.get(5, TimeUnit.SECONDS);
            unblock.get(5, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertThat(followRepository.count()).isZero();
        assertThat(
                blockRepository.findAllByBlockerIdOrderByCreatedAtDesc(blocker.profileId()).stream()
                        .filter(block -> block.getBlockedId().equals(blocked.profileId()))
                        .count()
        ).isLessThanOrEqualTo(1);
    }

    private String createInviteToken(String accessToken) throws Exception {
        String responseBody = mockMvc.perform(post("/api/invites")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return objectMapper.readTree(responseBody)
                .path("content")
                .path("token")
                .asText();
    }

    private AuthSession loginAndGetSession(String externalToken) throws Exception {
        SocialLoginRequest request = new SocialLoginRequest(AuthProvider.KAKAO, externalToken);

        String responseBody = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode content = objectMapper.readTree(responseBody).path("content");
        return new AuthSession(
                content.path("profile").path("id").asLong(),
                content.path("accessToken").asText()
        );
    }

    private record AuthSession(Long profileId, String accessToken) {
    }
}
