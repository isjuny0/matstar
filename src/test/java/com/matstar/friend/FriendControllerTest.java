package com.matstar.friend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.login.dto.SocialLoginRequest;
import com.matstar.auth.login.domain.AuthProvider;
import com.matstar.auth.identity.repository.AuthIdentityRepository;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.friend.repository.FollowRepository;
import com.matstar.friend.repository.InviteLinkRepository;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("친구 컨트롤러")
class FriendControllerTest {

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
    private JdbcTemplate jdbcTemplate;

    private static final String ADMIN_TOKEN = "test-admin-token";

    @BeforeEach
    void setUp() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    @Test
    @DisplayName("친구 관계를 해제하면 양방향 관계가 함께 삭제된다")
    void deleteFriendRelationDeletesBidirectionalRows() throws Exception {
        // given
        AuthSession inviter = loginAndGetSession("friend-owner-token");
        String token = createInviteToken(inviter.accessToken());
        AuthSession accepter = loginAndGetSession("friend-accepter-token");

        mockMvc.perform(post("/api/invites/{token}/accept", token)
                        .header("Authorization", "Bearer " + accepter.accessToken()))
                .andExpect(status().isOk());

        // when
        mockMvc.perform(delete("/api/follows/{friendProfileId}", accepter.profileId())
                        .header("Authorization", "Bearer " + inviter.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        assertThat(followRepository.count()).isEqualTo(0);
        assertThat(followRepository.existsByUserIdAndFriendUserId(inviter.profileId(), accepter.profileId())).isFalse();
        assertThat(followRepository.existsByUserIdAndFriendUserId(accepter.profileId(), inviter.profileId())).isFalse();
    }

    @Test
    @DisplayName("친구 관계가 없어도 삭제는 성공한다")
    void deleteFriendRelationIsIdempotent() throws Exception {
        // given
        AuthSession inviter = loginAndGetSession("friend-owner-token");
        AuthSession accepter = loginAndGetSession("friend-accepter-token");

        // when
        mockMvc.perform(delete("/api/follows/{friendProfileId}", accepter.profileId())
                        .header("Authorization", "Bearer " + inviter.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        assertThat(followRepository.count()).isEqualTo(0);
    }

    @Test
    @DisplayName("상대 프로필이 이미 삭제돼도 친구 관계 삭제는 성공한다")
    void deleteFriendRelationSucceedsWhenTargetProfileIsMissing() throws Exception {
        // given
        AuthSession inviter = loginAndGetSession("friend-owner-missing-target");
        AuthSession accepter = loginAndGetSession("friend-accepter-missing-target");

        jdbcTemplate.update("delete from auth_identities where profile_id = ?", accepter.profileId());
        jdbcTemplate.update("delete from profiles where id = ?", accepter.profileId());

        // when
        mockMvc.perform(delete("/api/follows/{friendProfileId}", accepter.profileId())
                        .header("Authorization", "Bearer " + inviter.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        assertThat(followRepository.count()).isEqualTo(0);
    }

    @Test
    @DisplayName("친구 목록을 조회하면 연결된 프로필이 반환된다")
    void getFriendsReturnsConnectedProfiles() throws Exception {
        // given
        AuthSession inviter = loginAndGetSession("friend-owner-token");
        String token = createInviteToken(inviter.accessToken());
        AuthSession accepter = loginAndGetSession("friend-accepter-token");

        mockMvc.perform(post("/api/invites/{token}/accept", token)
                        .header("Authorization", "Bearer " + accepter.accessToken()))
                .andExpect(status().isOk());

        // when
        mockMvc.perform(get("/api/follows")
                        .header("Authorization", "Bearer " + inviter.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(accepter.profileId()))
                .andExpect(jsonPath("$.content[0].nickname").value(
                        profileRepository.findById(accepter.profileId()).orElseThrow().getNickname()
                ));
    }

    @Test
    @DisplayName("정지된 친구는 친구 목록에서 제외된다")
    void getFriendsExcludesSuspendedProfiles() throws Exception {
        // given
        AuthSession inviter = loginAndGetSession("friend-owner-suspended-token");
        String token = createInviteToken(inviter.accessToken());
        AuthSession accepter = loginAndGetSession("friend-accepter-suspended-token");

        mockMvc.perform(post("/api/invites/{token}/accept", token)
                        .header("Authorization", "Bearer " + accepter.accessToken()))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/admin/profiles/{profileId}/suspend", accepter.profileId())
                        .header("X-Admin-Token", ADMIN_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        // when
        mockMvc.perform(get("/api/follows")
                        .header("Authorization", "Bearer " + inviter.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.length()").value(0));
    }

    @Test
    @DisplayName("친구가 없으면 빈 목록을 반환한다")
    void getFriendsReturnsEmptyListWhenNoFriendsExist() throws Exception {
        // given
        AuthSession user = loginAndGetSession("friend-owner-token");

        // when
        mockMvc.perform(get("/api/follows")
                        .header("Authorization", "Bearer " + user.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.length()").value(0));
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
