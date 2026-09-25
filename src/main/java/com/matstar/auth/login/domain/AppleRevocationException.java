package com.matstar.auth.login.domain;

public class AppleRevocationException extends RuntimeException {

    private final boolean retryable;
    private final String reason;

    public AppleRevocationException(boolean retryable, String reason) {
        super(reason);
        this.retryable = retryable;
        this.reason = reason;
    }

    public boolean retryable() {
        return retryable;
    }

    public String reason() {
        return reason;
    }
}
