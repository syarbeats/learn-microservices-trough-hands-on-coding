package com.example.shop.gateway.filter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.http.HttpHeaders;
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
    private static final Logger log = LoggerFactory.getLogger(UserHeadersFilter.class);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        HttpHeaders received = exchange.getRequest().getHeaders();
        if (received.getFirst(EMAIL_HEADER) != null || received.getFirst(ROLE_HEADER) != null) {
            log.warn("Removed forged user headers from {} {}, sent by {}", exchange.getRequest().getMethod(),
                    exchange.getRequest().getURI().getRawPath(), exchange.getRequest().getRemoteAddress());
        }
        ServerWebExchange clean = exchange.mutate().request(request -> request.headers(headers -> {
            // owasp-ignore-next-line A01:2021-004, A09:2021-003 -- drops forged headers, logged above
            headers.remove(EMAIL_HEADER);
            // owasp-ignore-next-line A01:2021-004, A09:2021-003 -- drops forged headers, logged above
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
