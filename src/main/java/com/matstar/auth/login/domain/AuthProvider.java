package com.matstar.auth.login.domain;

import com.fasterxml.jackson.annotation.JsonCreator;

import java.util.Locale;

public enum AuthProvider {
    KAKAO,
    APPLE;

    @JsonCreator
    public static AuthProvider from(String value) {
        return AuthProvider.valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}
