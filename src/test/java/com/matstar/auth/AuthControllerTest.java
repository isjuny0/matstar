package com.matstar.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.api.dto.SocialLoginRequest;
import com.matstar.auth.domain.AuthProvider;
import com.matstar.auth.repository.AuthIdentityRepository;
import com.matstar.auth.repository.ProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private AuthIdentityRepository authIdentityRepository;

    @BeforeEach
    void setUp() {
        authIdentityRepository.deleteAll();
        profileRepository.deleteAll();
    }

    @Test
    void loginCreatesProfileAndJwt() throws Exception {
        SocialLoginRequest request = new SocialLoginRequest(AuthProvider.KAKAO, "kakao-token-123", null);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.accessToken").exists())
                .andExpect(jsonPath("$.content.createdProfile").value(true))
                .andExpect(jsonPath("$.content.profile.nickname").value(org.hamcrest.Matchers.startsWith("kakao_")));

        assertThat(profileRepository.count()).isEqualTo(1);
        assertThat(authIdentityRepository.count()).isEqualTo(1);
    }

    @Test
    void loginWithSameTokenReusesIdentity() throws Exception {
        SocialLoginRequest request = new SocialLoginRequest(AuthProvider.APPLE, "apple-token-123", "애플유저");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.createdProfile").value(true));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.createdProfile").value(false));

        assertThat(profileRepository.findAll().get(0).getNickname()).isEqualTo("애플유저");
        assertThat(profileRepository.count()).isEqualTo(1);
        assertThat(authIdentityRepository.count()).isEqualTo(1);
    }
}
