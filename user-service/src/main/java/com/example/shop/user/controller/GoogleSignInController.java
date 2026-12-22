package com.example.shop.user.controller;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.shop.user.dto.GoogleSignIn;
import com.example.shop.user.model.User;
import com.example.shop.user.service.UserService;
import com.example.shop.user.service.UserService.UserConflictException;

/** Only for the gateway. It has no route for /internal, so browsers can't reach this. */
@Hidden
@RestController
public class GoogleSignInController {

    private final UserService userService;

    public GoogleSignInController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping("/internal/google-sign-in")
    public User signIn(@Valid @RequestBody GoogleSignIn google) {
        return userService.signInWithGoogle(google);
    }

    @ExceptionHandler(UserConflictException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public void conflict() {
    }
}
