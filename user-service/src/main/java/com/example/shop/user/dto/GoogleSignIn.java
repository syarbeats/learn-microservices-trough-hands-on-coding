package com.example.shop.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** What the gateway knows about a user after Google has confirmed their identity. */
public record GoogleSignIn(@NotBlank String subject, @NotBlank @Email String email, @NotBlank String fullName) {
}
