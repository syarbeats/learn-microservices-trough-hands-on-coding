package com.example.shop.gateway.service;

import java.util.Map;

import org.springframework.cloud.client.loadbalancer.reactive.ReactorLoadBalancerExchangeFilterFunction;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcReactiveOAuth2UserService;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.userinfo.ReactiveOAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import reactor.core.publisher.Mono;

import com.example.shop.gateway.model.Account;
import com.example.shop.gateway.model.ShopUser;

/** Runs after Google has confirmed who the user is: looks up, or creates, their shop account. */
@Service
public class ShopUserService implements ReactiveOAuth2UserService<OidcUserRequest, OidcUser> {

    private final OidcReactiveOAuth2UserService google = new OidcReactiveOAuth2UserService();
    private final WebClient userService;
    private final PasswordSessionService passwordSessions;

    public ShopUserService(ReactorLoadBalancerExchangeFilterFunction loadBalancer,
                           PasswordSessionService passwordSessions) {
        this.passwordSessions = passwordSessions;
        this.userService = WebClient.builder().baseUrl("http://user-service").filter(loadBalancer).build();
    }

    @Override
    public Mono<OidcUser> loadUser(OidcUserRequest request) {
        return google.loadUser(request).flatMap(this::withAccount);
    }

    private Mono<OidcUser> withAccount(OidcUser user) {
        if (!googleOwnsEmail(user)) {
            return Mono.error(refused("Google does not vouch for this email address"));
        }
        String name = user.getFullName() == null ? user.getEmail() : user.getFullName();
        return userService.post().uri("/internal/google-sign-in")
                .bodyValue(Map.of("subject", user.getSubject(), "email", user.getEmail(), "fullName", name))
                .retrieve()
                .bodyToMono(Account.class)
                .onErrorMap(e -> new OAuth2AuthenticationException(new OAuth2Error("account_unavailable"), e))
                .filter(account -> "ACTIVE".equals(account.status()))
                .switchIfEmpty(Mono.error(() -> refused("This account is deactivated")))
                // user-service removes the password on the first Google sign-in, so whoever used it has to leave too.
                .flatMap(account -> passwordSessions.endAll(account).thenReturn(new ShopUser(user, account)));
    }

    /** True for Gmail and Google Workspace. Other addresses may since belong to someone else. */
    private static boolean googleOwnsEmail(OidcUser user) {
        return user.getEmail() != null && Boolean.TRUE.equals(user.getEmailVerified())
                && (user.getEmail().endsWith("@gmail.com") || user.getClaimAsString("hd") != null);
    }

    private static OAuth2AuthenticationException refused(String reason) {
        return new OAuth2AuthenticationException(new OAuth2Error("access_denied", reason, null));
    }
}
