package com.example.shop.user.model;

import java.time.Duration;

/** Why a user gets an email with a link, and how long that link works. */
public enum EmailPurpose {
    VERIFY_EMAIL(Duration.ofHours(24)),
    RESET_PASSWORD(Duration.ofHours(1));

    private final Duration validity;

    EmailPurpose(Duration validity) {
        this.validity = validity;
    }

    public Duration getValidity() { return validity; }
}
