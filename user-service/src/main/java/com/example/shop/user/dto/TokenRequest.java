package com.example.shop.user.dto;

import jakarta.validation.constraints.NotBlank;

/** The secret from an emailed link. */
public record TokenRequest(@NotBlank String token) {

    /** Keeps the token out of logs. */
    @Override
    public String toString() {
        return "TokenRequest[]";
    }
}
