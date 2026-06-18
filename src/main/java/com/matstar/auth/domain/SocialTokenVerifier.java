package com.matstar.auth.domain;

public interface SocialTokenVerifier {

    AuthProvider provider();

    SocialPrincipal verify(String externalToken);
}
