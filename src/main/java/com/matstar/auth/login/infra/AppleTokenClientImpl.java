package com.matstar.auth.login.infra;

import com.matstar.auth.login.domain.AppleTokenClient;
import com.matstar.auth.login.domain.AppleTokenExchangeResult;
import com.matstar.auth.login.domain.AppleRevocationException;
import com.matstar.auth.token.config.AuthProperties;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.ResourceAccessException;

import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.interfaces.ECPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;

@Component
@Profile("!test")
@Slf4j
public class AppleTokenClientImpl implements AppleTokenClient {

    private static final String APPLE_BASE_URL = "https://appleid.apple.com";
    private static final String TOKEN_PATH = "/auth/token";
    private static final String REVOKE_PATH = "/auth/revoke";
    private static final String APPLE_AUDIENCE = "https://appleid.apple.com";

    private final AuthProperties authProperties;
    private final RestClient restClient;

    @Autowired
    public AppleTokenClientImpl(AuthProperties authProperties) {
        this(authProperties, RestClient.builder()
                .baseUrl(APPLE_BASE_URL)
                .requestFactory(requestFactory())
                .build());
    }

    AppleTokenClientImpl(AuthProperties authProperties, RestClient restClient) {
        this.authProperties = authProperties;
        this.restClient = restClient;
    }

    @Override
    public AppleTokenExchangeResult exchangeAuthorizationCode(String authorizationCode) {
        if (authorizationCode == null || authorizationCode.isBlank()) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }

        try {
            AppleTokenResponse response = restClient.post()
                    .uri(TOKEN_PATH)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(tokenRequest(authorizationCode, "authorization_code"))
                    .retrieve()
                    .body(AppleTokenResponse.class);
            if (response == null) {
                log.error("Apple token exchange response is empty");
                throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
            }
            if (response.identityToken() == null || response.identityToken().isBlank()) {
                log.error("Apple token exchange response does not include id_token");
                throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
            }
            return new AppleTokenExchangeResult(response.refreshToken(), response.identityToken());
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().is4xxClientError()) {
                log.warn("Apple authorization code exchange was rejected: status={}", ex.getStatusCode());
                throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
            }
            log.error("Apple authorization code exchange failed: status={}", ex.getStatusCode());
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        } catch (RestClientException ex) {
            log.error("Apple authorization code exchange failed", ex);
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        }
    }

    @Override
    public void revokeRefreshToken(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }

        try {
            restClient.post()
                    .uri(REVOKE_PATH)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(tokenRequest(refreshToken, "refresh_token"))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            throw new AppleRevocationException(status == 429 || ex.getStatusCode().is5xxServerError(),
                    "HTTP_" + status);
        } catch (ResourceAccessException ex) {
            throw new AppleRevocationException(true, "NETWORK_ERROR");
        } catch (RestClientException ex) {
            throw new AppleRevocationException(false, "REQUEST_ERROR");
        }
    }

    private static SimpleClientHttpRequestFactory requestFactory() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(5000);
        return factory;
    }

    private MultiValueMap<String, String> tokenRequest(String value, String valueType) {
        MultiValueMap<String, String> request = new LinkedMultiValueMap<>();
        request.add("client_id", requiredProperty(authProperties.appleClientId(), "APPLE_CLIENT_ID"));
        request.add("client_secret", createClientSecret());
        request.add(valueType.equals("authorization_code") ? "code" : "token", value);
        request.add(valueType.equals("authorization_code") ? "grant_type" : "token_type_hint", valueType);
        return request;
    }

    private String createClientSecret() {
        try {
            Instant now = Instant.now();
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(requiredProperty(authProperties.appleTeamId(), "APPLE_TEAM_ID"))
                    .subject(requiredProperty(authProperties.appleClientId(), "APPLE_CLIENT_ID"))
                    .audience(APPLE_AUDIENCE)
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(now.plus(180, ChronoUnit.DAYS)))
                    .build();
            SignedJWT clientSecret = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.ES256)
                            .keyID(requiredProperty(authProperties.appleKeyId(), "APPLE_KEY_ID"))
                            .build(),
                    claims
            );
            clientSecret.sign(new ECDSASigner(applePrivateKey()));
            return clientSecret.serialize();
        } catch (JOSEException | java.security.GeneralSecurityException | IllegalArgumentException ex) {
            log.error("Apple client secret creation failed", ex);
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        }
    }

    private ECPrivateKey applePrivateKey() throws java.security.GeneralSecurityException {
        String pem = requiredProperty(authProperties.applePrivateKey(), "APPLE_PRIVATE_KEY")
                .replace("\\n", "\n")
                .replaceAll("-----BEGIN PRIVATE KEY-----|-----END PRIVATE KEY-----|\\s", "");
        byte[] keyBytes = Base64.getDecoder().decode(pem);
        PrivateKey privateKey = KeyFactory.getInstance("EC")
                .generatePrivate(new PKCS8EncodedKeySpec(keyBytes));
        return (ECPrivateKey) privateKey;
    }

    private String requiredProperty(String value, String propertyName) {
        if (value == null || value.isBlank()) {
            log.error("Apple login configuration is missing: {}", propertyName);
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        }
        return value;
    }

    private record AppleTokenResponse(
            @JsonProperty("refresh_token") String refreshToken,
            @JsonProperty("id_token") String identityToken
    ) {
    }
}
