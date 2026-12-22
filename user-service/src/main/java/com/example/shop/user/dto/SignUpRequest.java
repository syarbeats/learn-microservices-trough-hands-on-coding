package com.example.shop.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** What a visitor enters to open an account. There is no role: they always become a customer. */
public record SignUpRequest(@NotBlank @Email @Size(max = 255) @Schema(example = "cara@example.com") String email,
                            @NotBlank @Size(max = 255) @Schema(example = "Cara Lim") String fullName,
                            @NotNull @Size(min = 8, max = 128) @Schema(example = "correct horse battery") String password) {

    /** Keeps the password out of logs. */
    @Override
    public String toString() {
        return "SignUpRequest[email=" + email + "]";
    }
}
