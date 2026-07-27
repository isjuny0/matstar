package com.matstar.auth.login.infra;

import com.matstar.auth.login.domain.SocialPrincipal;
import com.matstar.auth.login.infra.KakaoSocialTokenVerifier;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KakaoSocialTokenVerifierTest {

    private static final String TOKEN = "kakao-access-token";
    private static final String KAKAO_USER_INFO_URL = "https://kapi.kakao.com/v2/user/me";

    @Test
    void verifyReturnsPrincipalWhenKakaoRespondsSuccessfully() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://kapi.kakao.com");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KakaoSocialTokenVerifier verifier = new KakaoSocialTokenVerifier(builder.build());

        server.expect(requestTo(KAKAO_USER_INFO_URL))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andRespond(withSuccess("""
                        {
                          "id": 123456,
                          "kakao_account": {
                            "email": "juny@example.com",
                            "profile": {
                              "nickname": "준영",
                              "profile_image_url": "https://example.com/avatar.png"
                            }
                          }
                        }
                        """, MediaType.APPLICATION_JSON));

        SocialPrincipal principal = verifier.verify(TOKEN);

        assertThat(principal.subject()).isEqualTo("123456");
        assertThat(principal.nickname()).isEqualTo("준영");
        assertThat(principal.avatarUrl()).isEqualTo("https://example.com/avatar.png");
        server.verify();
    }

    @Test
    void verifyReturnsUnauthorizedWhenKakaoRejectsToken() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://kapi.kakao.com");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KakaoSocialTokenVerifier verifier = new KakaoSocialTokenVerifier(builder.build());

        server.expect(requestTo(KAKAO_USER_INFO_URL))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andRespond(withStatus(org.springframework.http.HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> verifier.verify(TOKEN))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getErrorCode()).isEqualTo(GlobalErrorCode.UNAUTHORIZED));
        server.verify();
    }

    @Test
    void verifyReturnsInternalServerErrorWhenKakaoResponseCannotBeParsed() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://kapi.kakao.com");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KakaoSocialTokenVerifier verifier = new KakaoSocialTokenVerifier(builder.build());

        server.expect(requestTo(KAKAO_USER_INFO_URL))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andRespond(withSuccess("not-json", MediaType.TEXT_PLAIN));

        assertThatThrownBy(() -> verifier.verify(TOKEN))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getErrorCode())
                        .isEqualTo(GlobalErrorCode.INTERNAL_SERVER_ERROR));
        server.verify();
    }

    @Test
    void verifyReturnsInternalServerErrorWhenKakaoResponseIsMalformed() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://kapi.kakao.com");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KakaoSocialTokenVerifier verifier = new KakaoSocialTokenVerifier(builder.build());

        server.expect(requestTo(KAKAO_USER_INFO_URL))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andRespond(withSuccess("""
                        {
                          "kakao_account": {
                            "profile": {
                              "nickname": "준영"
                            }
                          }
                        }
                        """, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> verifier.verify(TOKEN))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getErrorCode())
                        .isEqualTo(GlobalErrorCode.INTERNAL_SERVER_ERROR));
        server.verify();
    }
}
