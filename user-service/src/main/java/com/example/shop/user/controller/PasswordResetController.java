package com.example.shop.user.controller;

import java.util.Map;

import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.shop.user.dto.EmailRequest;
import com.example.shop.user.dto.PasswordReset;
import com.example.shop.user.model.User;
import com.example.shop.user.service.EmailTokenService.InvalidTokenException;
import com.example.shop.user.service.UserService;

@Tag(name = "Password reset")
@RestController
public class PasswordResetController {

    private final UserService userService;

    public PasswordResetController(UserService userService) {
        this.userService = userService;
    }

    @Operation(summary = "Send a link to choose a new password",
            description = "Answers the same whether or not there is an account with this email. "
                    + "Sends at most one email per minute to an account.")
    @ApiResponse(responseCode = "202", description = "Accepted")
    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void forgotPassword(@Valid @RequestBody EmailRequest request) {
        userService.requestPasswordReset(request.email());
    }

    /** Only for the gateway, which offers it as /api/reset-password and then ends the user's sessions. */
    @Hidden
    @PostMapping("/internal/password-reset")
    public User reset(@Valid @RequestBody PasswordReset reset) {
        return userService.resetPassword(reset);
    }

    @ExceptionHandler(InvalidTokenException.class)
    public ResponseEntity<Map<String, String>> invalidToken(InvalidTokenException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }
}
