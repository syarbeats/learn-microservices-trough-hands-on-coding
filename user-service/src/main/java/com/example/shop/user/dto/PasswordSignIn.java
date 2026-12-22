package com.example.shop.user.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** What a user entered to sign in. */
public record PasswordSignIn(@NotNull String email, @NotNull @Size(max = 128) String password) {

    /** Keeps the password out of logs. */
    @Override
    public String toString() {
        return "PasswordSignIn[email=" + email + "]";
    }
}
