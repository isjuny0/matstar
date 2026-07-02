package com.matstar.friend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.api.dto.SocialLoginRequest;
import com.matstar.auth.domain.AuthProvider;
import com.matstar.auth.repository.AuthIdentityRepository;
import com.matstar.auth.repository.ProfileRepository;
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

import java.sql.Timestamp;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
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

    @BeforeEach
    void setUp() {
        followRepository.deleteAll();
        inviteLinkRepository.deleteAll();
        authIdentityRepository.deleteAll();
        profileRepository.deleteAll();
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
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        assertThat(inviteLinkRepository.findByToken(token)).isPresent();
        assertThat(inviteLinkRepository.findByToken(token).orElseThrow().getUseCount()).isEqualTo(1);
        assertThat(followRepository.existsByUserIdAndFriendUserId(inviter.profileId(), accepter.profileId())).isTrue();
        assertThat(followRepository.existsByUserIdAndFriendUserId(accepter.profileId(), inviter.profileId())).isTrue();
    }

    @Test
    @DisplayName("같은 사용자가 같은 초대 링크를 다시 수락하면 멱등하게 처리된다")
    void acceptInviteLinkIsIdempotentForSameUser() throws Exception {
        // given
        AuthSession inviter = loginAndGetSession("invite-owner-token");
        String token = createInviteToken(inviter.accessToken());
        AuthSession accepter = loginAndGetSession("invite-friend-token");

        // when
        mockMvc.perform(post("/api/invites/{token}/accept", token)
                        .header("Authorization", "Bearer " + accepter.accessToken()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/invites/{token}/accept", token)
                        .header("Authorization", "Bearer " + accepter.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        assertThat(followRepository.count()).isEqualTo(2);
        assertThat(inviteLinkRepository.findByToken(token).orElseThrow().getUseCount()).isEqualTo(1);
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
                .andExpect(jsonPath("$.code").value(GlobalErrorCode.BAD_REQUEST.getErrorCode()));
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
        String requestBody = """
                {
                  "provider": "KAKAO",
                  "externalToken": "%s",
                  "nickname": null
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
