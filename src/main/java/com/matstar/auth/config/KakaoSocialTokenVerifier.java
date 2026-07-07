package com.matstar.auth.config;

import com.matstar.auth.domain.AuthProvider;
import com.matstar.auth.domain.SocialPrincipal;
import com.matstar.auth.domain.SocialTokenVerifier;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Component
@Profile("!test")
public class KakaoSocialTokenVerifier implements SocialTokenVerifier {

    private final RestClient restClient;

    public KakaoSocialTokenVerifier() {
        this.restClient = RestClient.builder()
                .baseUrl("https://kapi.kakao.com")
                .build();
    }

    @Override
    public AuthProvider provider() {
        return AuthProvider.KAKAO;
    }

    @Override
    public SocialPrincipal verify(String externalToken) {
        if (externalToken == null || externalToken.isBlank()) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }

        try {
            Map<String, Object> response = restClient.get()
                    .uri("/v2/user/me")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + externalToken)
                    .retrieve()
                    .body(Map.class);

            Object idValue = response.get("id");
            if (idValue == null) {
                throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
            }

            String subject = String.valueOf(idValue);
            Map<String, Object> kakaoAccount = castMap(response.get("kakao_account"));
            Map<String, Object> profile = kakaoAccount == null ? null : castMap(kakaoAccount.get("profile"));
            String nickname = profile == null ? null : stringValue(profile.get("nickname"));
            String avatarUrl = profile == null ? null : stringValue(profile.get("profile_image_url"));
            String email = stringValue(kakaoAccount == null ? null : kakaoAccount.get("email"));

            return new SocialPrincipal(subject, email, nickname, avatarUrl);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> castMap(Object value) {
        if (value instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        return null;
    }

    private String stringValue(Object value) {
        if (value == null) {
            return null;
        }
        String stringValue = String.valueOf(value);
        return stringValue.isBlank() ? null : stringValue;
    }
}
