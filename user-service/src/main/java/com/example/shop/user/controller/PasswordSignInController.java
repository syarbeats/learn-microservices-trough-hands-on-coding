package com.example.shop.user.controller;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.example.shop.user.dto.PasswordSignIn;
import com.example.shop.user.model.User;
import com.example.shop.user.service.UserService;

/** Only for the gateway. It has no route for /internal, so browsers can't reach this. */
@Hidden
@RestController
public class PasswordSignInController {

    private final UserService userService;

    public PasswordSignInController(UserService userService) {
        this.userService = userService;
    }

    /** 401 for a wrong email and for a wrong password alike. */
    @PostMapping("/internal/password-sign-in")
    public ResponseEntity<User> signIn(@Valid @RequestBody PasswordSignIn signIn) {
        return userService.findByPassword(signIn)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).build());
    }
}
