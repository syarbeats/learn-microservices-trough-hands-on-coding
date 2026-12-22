package com.example.shop.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.example.shop.user.model.UserRole;

/** The editable part of an account, used to create and to update one. */
public record UserRequest(@NotBlank @Email @Size(max = 255) @Schema(example = "cara@example.com") String email,
                          @NotBlank @Size(max = 255) @Schema(example = "Cara Lim") String fullName,
                          @NotNull @Schema(example = "CUSTOMER") UserRole role) {
}
