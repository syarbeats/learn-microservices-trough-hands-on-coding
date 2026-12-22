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

import com.example.shop.user.dto.SignUpRequest;
import com.example.shop.user.model.User;
import com.example.shop.user.service.UserService;
import com.example.shop.user.service.UserService.UserConflictException;

@Tag(name = "Sign-up")
@RestController
public class SignUpController {

    private final UserService userService;

    public SignUpController(UserService userService) {
        this.userService = userService;
    }

    @Operation(summary = "Open a customer account with a password",
            description = "Open to everyone. Sends an email with a link that verifies the address. "
                    + "The new user can log in after that.")
    @ApiResponse(responseCode = "201", description = "The new customer", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid email, missing name, or a password under 8 characters",
            content = @Content)
    @ApiResponse(responseCode = "409", description = "There is already an account with this email", content = @Content)
    @PostMapping("/sign-up")
    @ResponseStatus(HttpStatus.CREATED)
    public User signUp(@Valid @RequestBody SignUpRequest request) {
        return userService.signUp(request);
    }

    @ExceptionHandler(UserConflictException.class)
    public ResponseEntity<Map<String, String>> conflict(UserConflictException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", e.getMessage()));
    }
}
