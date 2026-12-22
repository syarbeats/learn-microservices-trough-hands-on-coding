package com.example.shop.notification.events;

/** Consumed from the {@code account.email} exchange (own copy of the contract). */
public record AccountEmailEvent(String purpose, String email, String token, long validHours) {

    /** Keeps the token out of logs. */
    @Override
    public String toString() {
        return "AccountEmailEvent[purpose=" + purpose + ", email=" + email + "]";
    }
}
