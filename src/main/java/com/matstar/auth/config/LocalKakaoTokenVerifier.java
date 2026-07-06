package com.matstar.auth.config;

import com.matstar.auth.domain.AuthProvider;
import com.matstar.auth.domain.SocialPrincipal;
import com.matstar.auth.domain.SocialTokenVerifier;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import org.springframework.http.HttpHeaders;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Component
@Profile({"local", "test"})
public class LocalKakaoTokenVerifier implements SocialTokenVerifier {

    private static final String[] SYNTHETIC_TOKEN_PREFIXES = {
            "kakao-token-",
            "jwt-auth-token",
            "friend-",
            "invite-",
            "rating-",
            "map-rating-",
            "invalid-token"
    };

    private final RestClient restClient = RestClient.builder()
            .baseUrl("https://kapi.kakao.com")
            .build();

    @Override
    public AuthProvider provider() {
        return AuthProvider.KAKAO;
    }

    @Override
    public SocialPrincipal verify(String externalToken) {
        if (isSyntheticToken(externalToken)) {
            return new SocialPrincipal(
                    LocalTokenVerifierHelper.resolveSubject(AuthProvider.KAKAO, externalToken),
                    null,
                    LocalTokenVerifierHelper.resolveNickname(AuthProvider.KAKAO, externalToken),
                    null
            );
        }

        try {
            Map<String, Object> response = restClient.get()
                    .uri("/v2/user/me")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + externalToken)
                    .retrieve()
                    .body(Map.class);

            if (response == null || response.get("id") == null) {
                throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
            }

            Map<String, Object> kakaoAccount = castMap(response.get("kakao_account"));
            Map<String, Object> profile = kakaoAccount == null ? null : castMap(kakaoAccount.get("profile"));
            return new SocialPrincipal(
                    String.valueOf(response.get("id")),
                    stringValue(kakaoAccount == null ? null : kakaoAccount.get("email")),
                    profile == null ? null : stringValue(profile.get("nickname")),
                    profile == null ? null : stringValue(profile.get("profile_image_url"))
            );
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
    }

    private boolean isSyntheticToken(String externalToken) {
        if (externalToken == null || externalToken.isBlank()) {
            return false;
        }

        for (String prefix : SYNTHETIC_TOKEN_PREFIXES) {
            if (externalToken.startsWith(prefix)) {
                return true;
            }
        }
        return false;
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
