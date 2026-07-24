package com.matstar.auth.login.domain;

public interface SocialTokenVerifier {

    AuthProvider provider();

    SocialPrincipal verify(String externalToken);
}
