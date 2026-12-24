package com.example.shop.gateway.service;

import java.util.Map;
import java.util.Objects;

import org.springframework.cloud.client.loadbalancer.reactive.ReactorLoadBalancerExchangeFilterFunction;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.ReactiveAuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import com.example.shop.gateway.model.Account;
import com.example.shop.gateway.model.PasswordUser;

/** Signs a user in with email and password. user-service keeps the passwords and checks them. */
@Service
public class PasswordAuthenticationManager implements ReactiveAuthenticationManager {

    private final WebClient userService;

    public PasswordAuthenticationManager(ReactorLoadBalancerExchangeFilterFunction loadBalancer) {
        this.userService = WebClient.builder().baseUrl("http://user-service").filter(loadBalancer).build();
    }

    @Override
    public Mono<Authentication> authenticate(Authentication entered) {
        return userService.post().uri("/internal/password-sign-in")
                .bodyValue(Map.of("email", entered.getName(),
                        "password", Objects.toString(entered.getCredentials(), "")))
                .retrieve()
                // 401: no such email and password. 400: too long to be a password.
                .onStatus(status -> status == HttpStatus.UNAUTHORIZED || status == HttpStatus.BAD_REQUEST,
                        response -> Mono.error(new BadCredentialsException("Wrong email or password")))
                .bodyToMono(Account.class)
                .onErrorMap(e -> !(e instanceof AuthenticationException),
                        e -> new AuthenticationServiceException("user-service did not answer", e))
                .map(PasswordAuthenticationManager::signedIn);
    }

    private static Authentication signedIn(Account account) {
        if (!"ACTIVE".equals(account.status())) {
            throw new DisabledException("This account is deactivated");
        }
        if (!account.emailVerified()) {
            throw new EmailNotVerifiedException();
        }
        return UsernamePasswordAuthenticationToken.authenticated(new PasswordUser(account), null,
                // owasp-ignore-next-line A01:2021-004 -- gives the user the role that user-service returned
                AuthorityUtils.createAuthorityList("ROLE_" + account.role()));
    }
}
