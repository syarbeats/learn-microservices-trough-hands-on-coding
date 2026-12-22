package com.example.shop.gateway.service;

import org.springframework.security.authentication.AccountStatusException;

/** The password is right, but the user has not opened the link in the verification email yet. */
public class EmailNotVerifiedException extends AccountStatusException {

    public EmailNotVerifiedException() {
        super("The email address is not verified");
    }
}
