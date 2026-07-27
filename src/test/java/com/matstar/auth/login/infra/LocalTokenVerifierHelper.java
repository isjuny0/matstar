package com.matstar.auth.login.infra;

import com.matstar.auth.login.domain.AuthProvider;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import lombok.experimental.UtilityClass;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@UtilityClass
class LocalTokenVerifierHelper {

    String resolveSubject(AuthProvider provider, String externalToken) {
        if (externalToken == null || externalToken.isBlank()) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }

        String digest = hash(provider.name() + ":" + externalToken);
        return provider.name().toLowerCase() + "-" + digest.substring(0, 24);
    }

    String resolveNickname(AuthProvider provider, String externalToken) {
        if (externalToken == null || externalToken.isBlank()) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }

        String digest = hash(provider.name() + ":nickname:" + externalToken);
        return provider.name().toLowerCase() + "_" + digest.substring(0, 12);
    }

    private String hash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm is not available", ex);
        }
    }
}
