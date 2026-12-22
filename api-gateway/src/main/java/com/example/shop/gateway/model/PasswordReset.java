package com.example.shop.gateway.model;

/** The secret from a reset link, and the password to set. user-service checks both. */
public record PasswordReset(String token, String password) {

    /** Keeps the token and the password out of logs. */
    @Override
    public String toString() {
        return "PasswordReset[]";
    }
}
