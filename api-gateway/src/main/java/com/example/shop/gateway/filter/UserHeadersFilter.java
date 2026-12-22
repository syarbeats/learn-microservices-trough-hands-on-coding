package com.example.shop.gateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

import com.example.shop.gateway.model.Account;
import com.example.shop.gateway.model.SignedInUser;

/**
 * Tells the services who is calling. Headers with these names that come from outside are always
 * removed first, so a client can't pretend to be someone else.
 */
@Component
public class UserHeadersFilter implements GlobalFilter {

    public static final String EMAIL_HEADER = "X-User-Email";
    public static final String ROLE_HEADER = "X-User-Role";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerWebExchange clean = exchange.mutate().request(request -> request.headers(headers -> {
            headers.remove(EMAIL_HEADER);
            headers.remove(ROLE_HEADER);
        })).build();

        return exchange.getPrincipal()
                .ofType(Authentication.class)
                .map(Authentication::getPrincipal)
                .ofType(SignedInUser.class)
                .map(user -> withUser(clean, user.getAccount()))
                .defaultIfEmpty(clean)
                .flatMap(chain::filter);
    }

    private static ServerWebExchange withUser(ServerWebExchange exchange, Account account) {
        return exchange.mutate().request(request -> request.headers(headers -> {
            headers.set(EMAIL_HEADER, account.email());
            headers.set(ROLE_HEADER, account.role());
        })).build();
    }
}
