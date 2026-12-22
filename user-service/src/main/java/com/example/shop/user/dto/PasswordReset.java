package com.example.shop.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The secret from a reset link, and the password to set. */
public record PasswordReset(@NotBlank String token, @NotNull @Size(min = 8, max = 128) String password) {

    /** Keeps the token and the password out of logs. */
    @Override
    public String toString() {
        return "PasswordReset[]";
    }
}
