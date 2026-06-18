package com.matstar.auth.service;

import com.matstar.auth.domain.AuthProvider;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

final class NicknameGenerator {

    private NicknameGenerator() {
    }

    static String generate(AuthProvider provider, String subject) {
        String hashed = hash(provider.name() + ":" + subject);
        return provider.name().toLowerCase(Locale.ROOT) + "_" + hashed.substring(0, 20);
    }

    private static String hash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm is not available", ex);
        }
    }
}
