package com.example.shop.gateway.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.WebClientException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

import com.example.shop.gateway.model.PasswordReset;
import com.example.shop.gateway.service.PasswordResetService;

/** Here and not a route to user-service, because the sessions that have to end are in the gateway. */
@RestController
public class PasswordResetController {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetController.class);

    private final PasswordResetService passwordResets;

    public PasswordResetController(PasswordResetService passwordResets) {
        this.passwordResets = passwordResets;
    }

    @PostMapping("/api/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> reset(@RequestBody PasswordReset reset) {
        return passwordResets.reset(reset);
    }

    /** Passes on why user-service refused: the link is no longer valid, or the password too short. */
    @ExceptionHandler(WebClientResponseException.BadRequest.class)
    public ResponseEntity<String> refused(WebClientResponseException e) {
        return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON).body(e.getResponseBodyAsString());
    }

    @ExceptionHandler(WebClientException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public void unavailable(WebClientException e) {
        log.error("Password reset failed", e);
    }
}
