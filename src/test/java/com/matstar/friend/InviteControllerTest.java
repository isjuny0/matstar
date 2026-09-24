package com.matstar.friend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.login.dto.SocialLoginRequest;
import com.matstar.auth.login.domain.AuthProvider;
import com.matstar.auth.identity.repository.AuthIdentityRepository;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.friend.repository.BlockRepository;
import com.matstar.friend.repository.FollowRepository;
import com.matstar.friend.repository.InviteLinkRepository;
import com.matstar.global.exception.GlobalErrorCode;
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

import java.sql.Timestamp;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("초대 링크 컨트롤러")
class InviteControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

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

    @BeforeEach
    void setUp() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    @Test
    @DisplayName("초대 링크를 생성한다")
    void createInviteLink() throws Exception {
        // given
        AuthSession inviter = loginAndGetSession("invite-owner-token");

        // when
        String responseBody = mockMvc.perform(post("/api/invites")
                        .header("Authorization", "Bearer " + inviter.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.token").exists())
                .andExpect(jsonPath("$.content.maxUses").value(10))
                .andExpect(jsonPath("$.content.useCount").value(0))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode content = objectMapper.readTree(responseBody).path("content");
        assertThat(content.path("token").asText()).isNotBlank();
        assertThat(inviteLinkRepository.count()).isEqualTo(1);
        assertThat(profileRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("현재 활성 초대 링크를 조회한다")
    void getCurrentInviteLinkReturnsActiveInviteLink() throws Exception {
        // given
        AuthSession inviter = loginAndGetSession("invite-current-owner");
        String token = createInviteToken(inviter.accessToken());

        // when
        mockMvc.perform(get("/api/invites/current")
                        .header("Authorization", "Bearer " + inviter.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.token").value(token))
                .andExpect(jsonPath("$.content.maxUses").value(10))
                .andExpect(jsonPath("$.content.useCount").value(0));
    }

    @Test
    @DisplayName("활성 초대 링크가 없으면 null을 반환한다")
    void getCurrentInviteLinkReturnsNullWhenNoActiveInviteLinkExists() throws Exception {
        // given
        AuthSession inviter = loginAndGetSession("invite-current-empty");

        // when
        mockMvc.perform(get("/api/invites/current")
                        .header("Authorization", "Bearer " + inviter.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    @DisplayName("활성 초대 링크가 있으면 생성 요청은 기존 링크를 반환한다")
    void createInviteLinkReturnsExistingActiveInviteLink() throws Exception {
        // given
        AuthSession inviter = loginAndGetSession("invite-current-reuse");
        String firstToken = createInviteToken(inviter.accessToken());

        // when
        String secondToken = createInviteToken(inviter.accessToken());

        // then
        assertThat(secondToken).isEqualTo(firstToken);
        assertThat(inviteLinkRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("만료, 철회, 사용 소진 초대 링크는 현재 링크 조회에서 제외한다")
    void getCurrentInviteLinkExcludesInactiveInviteLinks() throws Exception {
        // given
        AuthSession inviter = loginAndGetSession("invite-current-inactive");
        String expiredToken = createInviteToken(inviter.accessToken());
        jdbcTemplate.update(
                "update invite_links set expires_at = ? where token = ?",
                Timestamp.from(Instant.now().minusSeconds(1)),
                expiredToken
        );

        // when
        assertCurrentInviteLinkIsEmpty(inviter.accessToken());

        String revokedToken = createInviteToken(inviter.accessToken());
        mockMvc.perform(delete("/api/invites/{token}", revokedToken)
                        .header("Authorization", "Bearer " + inviter.accessToken()))
                .andExpect(status().isOk());

        assertCurrentInviteLinkIsEmpty(inviter.accessToken());

        String exhaustedToken = createInviteToken(inviter.accessToken());
        jdbcTemplate.update(
                "update invite_links set use_count = max_uses where token = ?",
                exhaustedToken
        );

        // then
        assertCurrentInviteLinkIsEmpty(inviter.accessToken());
    }

    @Test
    @DisplayName("초대 링크 수락 시 양방향 친구 관계가 생성된다")
    void acceptInviteLinkCreatesBidirectionalFriendRelation() throws Exception {
        // given
        AuthSession inviter = loginAndGetSession("invite-owner-token");
        String token = createInviteToken(inviter.accessToken());
        AuthSession accepter = loginAndGetSession("invite-friend-token");

        // when
        mockMvc.perform(post("/api/invites/{token}/accept", token)
                        .header("Authorization", "Bearer " + accepter.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.newlyConnected").value(true));

        assertThat(inviteLinkRepository.findByToken(token)).isPresent();
        assertThat(inviteLinkRepository.findByToken(token).orElseThrow().getUseCount()).isEqualTo(1);
        assertThat(followRepository.existsByUserIdAndFriendUserId(inviter.profileId(), accepter.profileId())).isTrue();
        assertThat(followRepository.existsByUserIdAndFriendUserId(accepter.profileId(), inviter.profileId())).isTrue();
    }

    @Test
    @DisplayName("이미 연결된 상태에서 같은 초대 링크를 다시 열면 기존 연결로 응답한다")
    void acceptInviteLinkReturnsSuccessWhenAlreadyConnected() throws Exception {
        // given
        AuthSession inviter = loginAndGetSession("invite-owner-token");
        String token = createInviteToken(inviter.accessToken());
        AuthSession accepter = loginAndGetSession("invite-friend-token");

        // when
        mockMvc.perform(post("/api/invites/{token}/accept", token)
                        .header("Authorization", "Bearer " + accepter.accessToken()))
                .andExpect(status().isOk());

        assertThat(inviteLinkRepository.findByToken(token).orElseThrow().getUseCount()).isEqualTo(1);

        jdbcTemplate.update(
                "update invite_links set use_count = max_uses where token = ?",
                token
        );

        mockMvc.perform(post("/api/invites/{token}/accept", token)
                        .header("Authorization", "Bearer " + accepter.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.newlyConnected").value(false));

        assertThat(followRepository.count()).isEqualTo(2);
        assertThat(followRepository.existsByUserIdAndFriendUserId(inviter.profileId(), accepter.profileId())).isTrue();
        assertThat(followRepository.existsByUserIdAndFriendUserId(accepter.profileId(), inviter.profileId())).isTrue();
        assertThat(inviteLinkRepository.findByToken(token).orElseThrow().getUseCount()).isEqualTo(10);
    }

    @Test
    @DisplayName("같은 초대 토큰을 동시에 수락해도 친구 관계는 한 번만 생성된다")
    void acceptSameInviteLinkConcurrentlyCreatesFriendRelationOnce() throws Exception {
        // given
        AuthSession inviter = loginAndGetSession("invite-owner-token");
        String token = createInviteToken(inviter.accessToken());
        AuthSession accepter = loginAndGetSession("invite-friend-token");

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch startGate = new CountDownLatch(1);

        try {
            Future<Void> first = executor.submit(() -> {
                startGate.await(5, TimeUnit.SECONDS);
                mockMvc.perform(post("/api/invites/{token}/accept", token)
                                .header("Authorization", "Bearer " + accepter.accessToken()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.code").value("SUCCESS"));
                return null;
            });

            Future<Void> second = executor.submit(() -> {
                startGate.await(5, TimeUnit.SECONDS);
                mockMvc.perform(post("/api/invites/{token}/accept", token)
                                .header("Authorization", "Bearer " + accepter.accessToken()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.code").value("SUCCESS"));
                return null;
            });

            startGate.countDown();
            first.get(5, TimeUnit.SECONDS);
            second.get(5, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertThat(followRepository.count()).isEqualTo(2);
        assertThat(followRepository.existsByUserIdAndFriendUserId(inviter.profileId(), accepter.profileId())).isTrue();
        assertThat(followRepository.existsByUserIdAndFriendUserId(accepter.profileId(), inviter.profileId())).isTrue();
        assertThat(inviteLinkRepository.findByToken(token).orElseThrow().getUseCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("이미 연결된 상태면 초대 링크가 만료되어도 재수락은 성공한다")
    void acceptInviteLinkReturnsSuccessWhenAlreadyConnectedEvenIfExpired() throws Exception {
        // given
        AuthSession inviter = loginAndGetSession("invite-owner-token");
        String token = createInviteToken(inviter.accessToken());
        AuthSession accepter = loginAndGetSession("invite-friend-token");

        mockMvc.perform(post("/api/invites/{token}/accept", token)
                        .header("Authorization", "Bearer " + accepter.accessToken()))
                .andExpect(status().isOk());

        jdbcTemplate.update(
                "update invite_links set expires_at = ? where token = ?",
                Timestamp.from(Instant.now().minusSeconds(1)),
                token
        );

        // when
        mockMvc.perform(post("/api/invites/{token}/accept", token)
                        .header("Authorization", "Bearer " + accepter.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.newlyConnected").value(false));

        assertThat(followRepository.count()).isEqualTo(2);
        assertThat(inviteLinkRepository.findByToken(token).orElseThrow().getUseCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("이미 연결된 상태면 초대 링크가 철회되어도 재수락은 성공한다")
    void acceptInviteLinkReturnsSuccessWhenAlreadyConnectedEvenIfRevoked() throws Exception {
        // given
        AuthSession inviter = loginAndGetSession("invite-owner-token");
        String token = createInviteToken(inviter.accessToken());
        AuthSession accepter = loginAndGetSession("invite-friend-token");

        mockMvc.perform(post("/api/invites/{token}/accept", token)
                        .header("Authorization", "Bearer " + accepter.accessToken()))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/invites/{token}", token)
                        .header("Authorization", "Bearer " + inviter.accessToken()))
                .andExpect(status().isOk());

        // when
        mockMvc.perform(post("/api/invites/{token}/accept", token)
                        .header("Authorization", "Bearer " + accepter.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        assertThat(followRepository.count()).isEqualTo(2);
        assertThat(inviteLinkRepository.findByToken(token).orElseThrow().getUseCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("이미 연결된 상태면 초대 링크가 최대 사용 횟수를 초과해도 재수락은 성공한다")
    void acceptInviteLinkReturnsSuccessWhenAlreadyConnectedEvenIfExhausted() throws Exception {
        // given
        AuthSession inviter = loginAndGetSession("invite-owner-token");
        String token = createInviteToken(inviter.accessToken());
        AuthSession accepter = loginAndGetSession("invite-friend-token");

        mockMvc.perform(post("/api/invites/{token}/accept", token)
                        .header("Authorization", "Bearer " + accepter.accessToken()))
                .andExpect(status().isOk());

        jdbcTemplate.update(
                "update invite_links set use_count = max_uses where token = ?",
                token
        );

        // when
        mockMvc.perform(post("/api/invites/{token}/accept", token)
                        .header("Authorization", "Bearer " + accepter.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        assertThat(followRepository.count()).isEqualTo(2);
        assertThat(inviteLinkRepository.findByToken(token).orElseThrow().getUseCount()).isEqualTo(10);
    }

    @Test
    @DisplayName("초대 수락과 차단이 동시에 들어와도 차단 상태가 유지된다")
    void acceptInviteLinkAndBlockConcurrentlyKeepsBlockedState() throws Exception {
        // given
        AuthSession inviter = loginAndGetSession("invite-block-owner");
        AuthSession accepter = loginAndGetSession("invite-block-target");
        String token = createInviteToken(inviter.accessToken());

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch startGate = new CountDownLatch(1);

        try {
            Future<Void> accept = executor.submit(() -> {
                startGate.await(5, TimeUnit.SECONDS);
                int status = mockMvc.perform(post("/api/invites/{token}/accept", token)
                                .header("Authorization", "Bearer " + accepter.accessToken()))
                        .andReturn()
                        .getResponse()
                        .getStatus();
                assertThat(status).isIn(200, 403);
                return null;
            });

            Future<Void> block = executor.submit(() -> {
                startGate.await(5, TimeUnit.SECONDS);
                mockMvc.perform(post("/api/blocks/{userId}", accepter.profileId())
                                .header("Authorization", "Bearer " + inviter.accessToken()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.code").value("SUCCESS"));
                return null;
            });

            startGate.countDown();
            accept.get(5, TimeUnit.SECONDS);
            block.get(5, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertThat(followRepository.count()).isZero();
        assertThat(blockRepository.existsBetween(inviter.profileId(), accepter.profileId())).isTrue();
        assertThat(inviteLinkRepository.findByToken(token).orElseThrow().getUseCount()).isIn(0, 1);
    }

    @Test
    @DisplayName("서로 다른 초대 링크를 동시에 수락해도 데드락 없이 성공한다")
    void acceptDifferentInviteLinksConcurrently() throws Exception {
        // given
        AuthSession inviter = loginAndGetSession("invite-owner-token");
        AuthSession accepter = loginAndGetSession("invite-friend-token");
        String forwardToken = createInviteToken(inviter.accessToken());
        String reverseToken = createInviteToken(accepter.accessToken());

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch startGate = new CountDownLatch(1);

        try {
            Future<Void> forward = executor.submit(() -> {
                startGate.await(5, TimeUnit.SECONDS);
                mockMvc.perform(post("/api/invites/{token}/accept", forwardToken)
                                .header("Authorization", "Bearer " + accepter.accessToken()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.code").value("SUCCESS"));
                return null;
            });

            Future<Void> reverse = executor.submit(() -> {
                startGate.await(5, TimeUnit.SECONDS);
                mockMvc.perform(post("/api/invites/{token}/accept", reverseToken)
                                .header("Authorization", "Bearer " + inviter.accessToken()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.code").value("SUCCESS"));
                return null;
            });

            startGate.countDown();
            forward.get(5, TimeUnit.SECONDS);
            reverse.get(5, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertThat(followRepository.existsByUserIdAndFriendUserId(inviter.profileId(), accepter.profileId())).isTrue();
        assertThat(followRepository.existsByUserIdAndFriendUserId(accepter.profileId(), inviter.profileId())).isTrue();
        assertThat(
                inviteLinkRepository.findByToken(forwardToken).orElseThrow().getUseCount()
                        + inviteLinkRepository.findByToken(reverseToken).orElseThrow().getUseCount()
        ).isEqualTo(1);
    }

    @Test
    @DisplayName("만료된 초대 링크는 수락할 수 없다")
    void acceptExpiredInviteLink() throws Exception {
        // given
        AuthSession inviter = loginAndGetSession("invite-owner-token");
        String token = createInviteToken(inviter.accessToken());
        AuthSession accepter = loginAndGetSession("invite-friend-token");
        jdbcTemplate.update(
                "update invite_links set expires_at = ? where token = ?",
                Timestamp.from(Instant.now().minusSeconds(1)),
                token
        );

        // when
        mockMvc.perform(post("/api/invites/{token}/accept", token)
                        .header("Authorization", "Bearer " + accepter.accessToken()))
                // then
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.code").value(GlobalErrorCode.INVITE_LINK_EXPIRED.getErrorCode()));
    }

    @Test
    @DisplayName("초대 링크 생성자는 자신의 링크를 수락할 수 없다")
    void inviterCannotAcceptOwnInviteLink() throws Exception {
        // given
        AuthSession inviter = loginAndGetSession("invite-owner-token");
        String token = createInviteToken(inviter.accessToken());

        // when
        mockMvc.perform(post("/api/invites/{token}/accept", token)
                        .header("Authorization", "Bearer " + inviter.accessToken()))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(GlobalErrorCode.OWN_INVITE_LINK.getErrorCode()))
                .andExpect(jsonPath("$.message").value(GlobalErrorCode.OWN_INVITE_LINK.getMessage()));
    }

    @Test
    @DisplayName("존재하지 않는 초대 토큰은 거부된다")
    void acceptMissingInviteLink() throws Exception {
        // given
        AuthSession accepter = loginAndGetSession("invite-friend-token");

        // when
        mockMvc.perform(post("/api/invites/{token}/accept", "missing-token")
                        .header("Authorization", "Bearer " + accepter.accessToken()))
                // then
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(GlobalErrorCode.NOT_FOUND.getErrorCode()));
    }

    @Test
    @DisplayName("초대 링크는 최대 사용 횟수를 초과하면 거부된다")
    void acceptInviteLinkRejectsWhenMaxUsesExceeded() throws Exception {
        // given
        AuthSession inviter = loginAndGetSession("invite-owner-token");
        String token = createInviteToken(inviter.accessToken());
        jdbcTemplate.update(
                "update invite_links set use_count = max_uses where token = ?",
                token
        );
        AuthSession accepter = loginAndGetSession("invite-friend-token");

        // when
        mockMvc.perform(post("/api/invites/{token}/accept", token)
                        .header("Authorization", "Bearer " + accepter.accessToken()))
                // then
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.code").value(GlobalErrorCode.INVITE_LINK_EXHAUSTED.getErrorCode()));
    }

    @Test
    @DisplayName("초대 링크를 철회하면 이후 수락할 수 없다")
    void revokeInviteLinkMakesTokenUnusable() throws Exception {
        // given
        AuthSession inviter = loginAndGetSession("invite-owner-token");
        String token = createInviteToken(inviter.accessToken());
        AuthSession accepter = loginAndGetSession("invite-friend-token");

        // when
        mockMvc.perform(delete("/api/invites/{token}", token)
                        .header("Authorization", "Bearer " + inviter.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        assertThat(inviteLinkRepository.findByToken(token).orElseThrow().isRevoked()).isTrue();

        mockMvc.perform(post("/api/invites/{token}/accept", token)
                        .header("Authorization", "Bearer " + accepter.accessToken()))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.code").value(GlobalErrorCode.INVITE_LINK_REVOKED.getErrorCode()));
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

    private void assertCurrentInviteLinkIsEmpty(String accessToken) throws Exception {
        mockMvc.perform(get("/api/invites/current")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content").isEmpty());
    }

    private AuthSession loginAndGetSession(String externalToken) throws Exception {
        String requestBody = """
                {
                  "provider": "KAKAO",
                  "externalToken": "%s"
                }
                """.formatted(externalToken);

        String responseBody = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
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
