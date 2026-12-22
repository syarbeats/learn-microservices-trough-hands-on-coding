package com.example.shop.user.controller;

import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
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
import com.example.shop.user.dto.TokenRequest;
import com.example.shop.user.service.EmailTokenService.InvalidTokenException;
import com.example.shop.user.service.UserService;

@Tag(name = "Sign-up")
@RestController
public class EmailVerificationController {

    private final UserService userService;

    public EmailVerificationController(UserService userService) {
        this.userService = userService;
    }

    @Operation(summary = "Verify an email address with the token from the emailed link")
    @ApiResponse(responseCode = "204", description = "Verified: the user can log in now")
    @ApiResponse(responseCode = "400", description = "The link has expired or was already used", content = @Content)
    @PostMapping("/verify-email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verify(@Valid @RequestBody TokenRequest request) {
        userService.verifyEmail(request.token());
    }

    @Operation(summary = "Send the verification link again",
            description = "Answers the same whether or not there is an account that needs one. "
                    + "Sends at most one email per minute to an account.")
    @ApiResponse(responseCode = "202", description = "Accepted")
    @PostMapping("/verify-email/resend")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void resend(@Valid @RequestBody EmailRequest request) {
        userService.resendVerification(request.email());
    }

    @ExceptionHandler(InvalidTokenException.class)
    public ResponseEntity<Map<String, String>> invalidToken(InvalidTokenException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }
}
