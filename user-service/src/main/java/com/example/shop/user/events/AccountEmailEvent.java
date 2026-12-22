package com.example.shop.user.events;

/** Published to the {@code account.email} exchange: notification-service writes and sends the email. */
public record AccountEmailEvent(String purpose, String email, String token, long validHours) {

    /** Keeps the token out of logs. */
    @Override
    public String toString() {
        return "AccountEmailEvent[purpose=" + purpose + ", email=" + email + "]";
    }
}
