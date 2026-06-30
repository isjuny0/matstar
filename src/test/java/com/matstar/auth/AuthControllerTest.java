package com.matstar.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.api.dto.SocialLoginRequest;
import com.matstar.auth.domain.AuthProvider;
import com.matstar.auth.repository.AuthIdentityRepository;
import com.matstar.auth.repository.ProfileRepository;
import com.matstar.auth.config.LocalKakaoTokenVerifier;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("인증 컨트롤러")
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private AuthIdentityRepository authIdentityRepository;

    @SpyBean
    private LocalKakaoTokenVerifier localKakaoTokenVerifier;

    @BeforeEach
    void setUp() {
        authIdentityRepository.deleteAll();
        profileRepository.deleteAll();
    }

    @Test
    @DisplayName("카카오 로그인 시 프로필과 JWT를 생성한다")
    void loginCreatesProfileAndJwt() throws Exception {
        // given
        SocialLoginRequest request = new SocialLoginRequest(AuthProvider.KAKAO, "kakao-token-123", null);

        // when
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.accessToken").exists())
                .andExpect(jsonPath("$.content.createdProfile").value(true))
                .andExpect(jsonPath("$.content.profile.nickname").value(org.hamcrest.Matchers.startsWith("kakao_")));

        assertThat(profileRepository.count()).isEqualTo(1);
        assertThat(authIdentityRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 토큰으로 다시 로그인하면 기존 인증 정보를 재사용한다")
    void loginWithSameTokenReusesIdentity() throws Exception {
        // given
        SocialLoginRequest request = new SocialLoginRequest(AuthProvider.APPLE, "apple-token-123", "애플유저");

        // when
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.createdProfile").value(true));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.createdProfile").value(false));

        assertThat(profileRepository.findAll().get(0).getNickname()).isEqualTo("애플유저");
        assertThat(profileRepository.count()).isEqualTo(1);
        assertThat(authIdentityRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("provider가 없으면 요청을 거부한다")
    void loginRejectsMissingProvider() throws Exception {
        // given
        String requestBody = """
                {
                  "externalToken": "kakao-token-123",
                  "nickname": null
                }
                """;

        // when
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("externalToken이 없으면 요청을 거부한다")
    void loginRejectsMissingExternalToken() throws Exception {
        // given
        String requestBody = """
                {
                  "provider": "KAKAO",
                  "nickname": null
                }
                """;

        // when
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("잘못된 JSON 바디는 요청을 거부한다")
    void loginRejectsMalformedJson() throws Exception {
        // given

        // when
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"KAKAO\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("잘못된 외부 토큰은 거부한다")
    void loginRejectsInvalidExternalToken() throws Exception {
        // given
        doThrow(new ApiException(GlobalErrorCode.UNAUTHORIZED))
                .when(localKakaoTokenVerifier)
                .verify("invalid-token");

        SocialLoginRequest request = new SocialLoginRequest(AuthProvider.KAKAO, "invalid-token", null);

        // when
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                // then
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }
}
