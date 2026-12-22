package com.example.shop.gateway.config;

import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.session.InMemoryReactiveSessionRegistry;
import org.springframework.security.core.session.ReactiveSessionRegistry;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.WebFilterExchange;
import org.springframework.security.web.server.authentication.HttpStatusServerEntryPoint;
import org.springframework.security.web.server.authentication.RedirectServerAuthenticationFailureHandler;
import org.springframework.security.web.server.authentication.RedirectServerAuthenticationSuccessHandler;
import org.springframework.security.web.server.authentication.RegisterSessionServerAuthenticationSuccessHandler;
import org.springframework.security.web.server.authentication.SessionLimit;
import org.springframework.security.web.server.authentication.logout.HttpStatusReturningServerLogoutSuccessHandler;
import org.springframework.security.web.server.csrf.CookieServerCsrfTokenRepository;
import org.springframework.security.web.server.csrf.CsrfToken;
import org.springframework.security.web.server.csrf.ServerCsrfTokenRequestAttributeHandler;
import org.springframework.security.web.server.savedrequest.NoOpServerRequestCache;
import org.springframework.web.server.WebFilter;
import reactor.core.publisher.Mono;

import com.example.shop.gateway.service.PasswordAuthenticationManager;

/** Who may call what. The services behind the gateway trust it to have checked this. */
@Configuration
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    @Bean
    SecurityWebFilterChain security(ServerHttpSecurity http, PasswordAuthenticationManager passwords,
                                    ReactiveSessionRegistry sessions) {
        var signInFailed = new RedirectServerAuthenticationFailureHandler("/?signin=failed");
        return http
                .authorizeExchange(access -> access
                        .pathMatchers(HttpMethod.GET, "/api/products/**", "/api/inventory/**").permitAll()
                        .pathMatchers(HttpMethod.POST, "/api/sign-up").permitAll()
                        .pathMatchers("/actuator/health", "/swagger-ui.html", "/swagger-ui/**", "/webjars/**",
                                "/v3/api-docs/**", "/api-docs/**").permitAll()
                        .pathMatchers("/api/me", "/api/orders/**").authenticated()
                        .pathMatchers("/api/**", "/actuator/**").hasRole("ADMIN")
                        .anyExchange().denyAll())
                // Email and password, as the form fields "username" and "password".
                .formLogin(login -> login
                        .loginPage("/api/login")
                        .authenticationManager(passwords)
                        .authenticationSuccessHandler(handlers -> {
                            handlers.add(new RegisterSessionServerAuthenticationSuccessHandler(sessions));
                            handlers.add((exchange, user) -> {
                                exchange.getExchange().getResponse().setStatusCode(HttpStatus.NO_CONTENT);
                                return Mono.empty();
                            });
                        })
                        .authenticationFailureHandler(SecurityConfig::loginFailed))
                .oauth2Login(login -> login
                        .authenticationSuccessHandler(new RedirectServerAuthenticationSuccessHandler("/"))
                        .authenticationFailureHandler((exchange, e) -> {
                            log.warn("Google sign-in failed: {}", e.getMessage(), e.getCause());
                            return signInFailed.onAuthenticationFailure(exchange, e);
                        }))
                // Any number of sessions per user. This takes a session off the list when it ends.
                .sessionManagement(management -> management
                        .concurrentSessions(limit -> limit.maximumSessions(SessionLimit.UNLIMITED)))
                // The frontend calls the API with fetch, so answer 401 instead of redirecting to Google...
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(new HttpStatusServerEntryPoint(HttpStatus.UNAUTHORIZED)))
                // ...and always return to the shop after sign-in, not to the API call that got the 401.
                .requestCache(cache -> cache.requestCache(NoOpServerRequestCache.getInstance()))
                .logout(logout -> logout
                        .logoutSuccessHandler(new HttpStatusReturningServerLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                // The frontend reads the XSRF-TOKEN cookie and sends it back as the X-XSRF-TOKEN header.
                .csrf(csrf -> csrf
                        .csrfTokenRepository(CookieServerCsrfTokenRepository.withHttpOnlyFalse())
                        .csrfTokenRequestHandler(new ServerCsrfTokenRequestAttributeHandler()))
                .build();
    }

    /** Password sessions per user, so that ShopUserService can end them. */
    @Bean
    ReactiveSessionRegistry sessionRegistry() {
        return new InMemoryReactiveSessionRegistry();
    }

    /** Says what went wrong as {"error": "..."}, like the services do. */
    private static Mono<Void> loginFailed(WebFilterExchange exchange, AuthenticationException e) {
        ServerHttpResponse response = exchange.getExchange().getResponse();
        if (e instanceof AuthenticationServiceException) {
            log.error("Password sign-in failed", e);
            response.setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
            return response.setComplete();
        }
        String reason = e instanceof DisabledException ? "This account is deactivated." : "Wrong email or password.";
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        return response.writeWith(Mono.just(response.bufferFactory()
                .wrap("{\"error\":\"%s\"}".formatted(reason).getBytes(StandardCharsets.UTF_8))));
    }

    /** The CSRF cookie is only written when something asks for the token, so ask on every request. */
    @Bean
    WebFilter csrfCookieFilter() {
        return (exchange, chain) -> {
            Mono<CsrfToken> token = exchange.getAttribute(CsrfToken.class.getName());
            return (token == null ? Mono.empty() : token).then(chain.filter(exchange));
        };
    }
}
