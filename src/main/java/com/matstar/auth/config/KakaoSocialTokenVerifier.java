package com.matstar.auth.config;

import com.matstar.auth.domain.AuthProvider;
import com.matstar.auth.domain.SocialPrincipal;
import com.matstar.auth.domain.SocialTokenVerifier;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Component
@Profile("!test")
@Slf4j
public class KakaoSocialTokenVerifier implements SocialTokenVerifier {

    private static final String KAKAO_USER_INFO_PATH = "/v2/user/me";
    private final RestClient restClient;

    public KakaoSocialTokenVerifier() {
        this(RestClient.builder().baseUrl("https://kapi.kakao.com").build());
    }

    KakaoSocialTokenVerifier(RestClient restClient) {
        this.restClient = restClient;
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
                    .uri(KAKAO_USER_INFO_PATH)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + externalToken)
                    .retrieve()
                    .body(Map.class);

            if (response == null) {
                log.error("Kakao user info response is empty");
                throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
            }

            Object idValue = response.get("id");
            if (idValue == null) {
                log.error("Kakao user info response does not contain id");
                throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
            }

            String subject = String.valueOf(idValue);
            Map<String, Object> kakaoAccount = castMap(response.get("kakao_account"));
            Map<String, Object> profile = kakaoAccount == null ? null : castMap(kakaoAccount.get("profile"));
            String nickname = profile == null ? null : stringValue(profile.get("nickname"));
            String avatarUrl = profile == null ? null : stringValue(profile.get("profile_image_url"));
            String email = stringValue(kakaoAccount == null ? null : kakaoAccount.get("email"));

            return new SocialPrincipal(subject, email, nickname, avatarUrl);
        } catch (RestClientResponseException ex) {
            if (isUnauthorized(ex)) {
                log.warn("Kakao token verification failed with unauthorized response: status={}", ex.getStatusCode());
                throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
            }
            log.error("Kakao token verification failed with downstream response: status={}", ex.getStatusCode(), ex);
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        } catch (RestClientException ex) {
            log.error("Kakao token verification failed due to client error", ex);
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Kakao token verification failed due to unexpected error", ex);
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        }
    }

    private boolean isUnauthorized(RestClientResponseException ex) {
        int statusCode = ex.getStatusCode().value();
        return statusCode == 400 || statusCode == 401 || statusCode == 403;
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
