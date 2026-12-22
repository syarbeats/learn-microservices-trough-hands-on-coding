package com.example.shop.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The address of the account that needs an email. */
public record EmailRequest(@NotBlank @Email @Size(max = 255) @Schema(example = "cara@example.com") String email) {
}
