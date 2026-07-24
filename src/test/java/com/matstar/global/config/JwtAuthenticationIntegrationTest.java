package com.matstar.global.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.login.dto.SocialLoginRequest;
import com.matstar.auth.login.domain.AuthProvider;
import com.matstar.auth.identity.repository.AuthIdentityRepository;
import com.matstar.rating.repository.IdempotencyRecordRepository;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import com.matstar.restaurant.service.KakaoLocalRestaurantClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import com.matstar.support.TestDatabaseCleaner;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("JWT 인증 통합")
class JwtAuthenticationIntegrationTest {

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
    private JdbcTemplate jdbcTemplate;

    @MockBean
    private KakaoLocalRestaurantClient kakaoLocalRestaurantClient;

    @BeforeEach
    void setUp() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    @Test
    @DisplayName("인증이 없으면 보호된 엔드포인트는 거부한다")
    void protectedEndpointRejectsMissingJwt() throws Exception {
        // when
                mockMvc.perform(get("/api/restaurants/nearby")
                        .param("latitude", "37.5665")
                        .param("longitude", "126.9780")
                        .param("radiusMeters", "1000")
                        .param("limit", "10"))
                // then
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("로그인으로 발급된 JWT는 보호된 엔드포인트에서 허용된다")
    void protectedEndpointAcceptsJwtIssuedByLogin() throws Exception {
        // given
        RestaurantEntity restaurant = new RestaurantEntity(
                "KAKAO",
                "auth-test-1",
                "인증 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        );
        when(kakaoLocalRestaurantClient.searchNearby(37.5665, 126.9780, 200, 10))
                .thenReturn(List.of(restaurant));

        String accessToken = loginAndGetAccessToken();

        // when
                mockMvc.perform(get("/api/restaurants/nearby")
                        .header("Authorization", "Bearer " + accessToken)
                        .param("latitude", "37.5665")
                        .param("longitude", "126.9780")
                        .param("radiusMeters", "1000")
                        .param("limit", "10"))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content[0].name").value("인증 식당"));
    }

    @Test
    @DisplayName("공개 로그인 엔드포인트는 잘못된 Bearer 헤더를 무시한다")
    void publicLoginIgnoresInvalidBearerHeader() throws Exception {
        // given
        SocialLoginRequest request = new SocialLoginRequest(AuthProvider.KAKAO, "jwt-auth-token-2");

        // when
        mockMvc.perform(post("/api/auth/login")
                        .header("Authorization", "Bearer invalid-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.accessToken").exists());
    }

    private String loginAndGetAccessToken() throws Exception {
        SocialLoginRequest request = new SocialLoginRequest(AuthProvider.KAKAO, "jwt-auth-token");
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
