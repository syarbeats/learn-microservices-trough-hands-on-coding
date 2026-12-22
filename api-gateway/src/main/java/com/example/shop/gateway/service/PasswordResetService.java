package com.example.shop.gateway.service;

import org.springframework.cloud.client.loadbalancer.reactive.ReactorLoadBalancerExchangeFilterFunction;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import com.example.shop.gateway.model.Account;
import com.example.shop.gateway.model.PasswordReset;

/** Sets a new password in user-service, and logs out whoever was using the old one. */
@Service
public class PasswordResetService {

    private final WebClient userService;
    private final PasswordSessionService passwordSessions;

    public PasswordResetService(ReactorLoadBalancerExchangeFilterFunction loadBalancer,
                                PasswordSessionService passwordSessions) {
        this.userService = WebClient.builder().baseUrl("http://user-service").filter(loadBalancer).build();
        this.passwordSessions = passwordSessions;
    }

    public Mono<Void> reset(PasswordReset reset) {
        return userService.post().uri("/internal/password-reset")
                .bodyValue(reset)
                .retrieve()
                .bodyToMono(Account.class)
                .flatMap(passwordSessions::endAll);
    }
}
