package com.example.shop.gateway.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.shop.gateway.model.Account;
import com.example.shop.gateway.model.SignedInUser;

/** Tells the frontend who is signed in. Answers 401 when nobody is. */
@RestController
public class MeController {

    @GetMapping("/api/me")
    public Account me(@AuthenticationPrincipal SignedInUser user) {
        return user.getAccount();
    }
}
