package com.example.shop.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.BodyInserters;

import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

import com.example.shop.gateway.model.Account;
import com.example.shop.gateway.service.ShopUserService;

/** Sign-up and password login with real sessions, against a fake user-service. */
@SpringBootTest
@AutoConfigureWebTestClient
@ActiveProfiles("test")
class PasswordLoginIntegrationTest {

    static final String SESSION = "SESSION";

    /** Knows ana (active), old (deactivated) and broken (answers 500), all with the password "secret-123". */
    static final DisposableServer userService = HttpServer.create().port(0)
            .route(routes -> routes
                    .post("/internal/password-sign-in", (request, response) -> request.receive().aggregate().asString()
                            .flatMap(body -> {
                                response.header("Content-Type", "application/json");
                                if (body.contains("broken@")) {
                                    return response.status(500).send().then();
                                }
                                if (!body.contains("\"secret-123\"")) {
                                    return response.status(401).send().then();
                                }
                                return response.sendString(Mono.just(body.contains("old@")
                                        ? account(3, "old@example.com", "DEACTIVATED")
                                        : account(2, "ana@example.com", "ACTIVE"))).then();
                            }))
                    .post("/sign-up", (request, response) -> response.status(201).send()))
            .bindNow();

    private static String account(int id, String email, String status) {
        return """
                {"id":%d,"email":"%s","fullName":"Test","role":"CUSTOMER","status":"%s","createdAt":"2026-12-22T08:00:00Z"}"""
                .formatted(id, email, status);
    }

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.discovery.client.simple.instances.user-service[0].uri",
                () -> "http://localhost:" + userService.port());
    }

    @AfterAll
    static void stopUserService() {
        userService.disposeNow();
    }

    @Autowired
    WebTestClient client;
    @Autowired
    ShopUserService google;

    @Test
    void thePasswordOpensASessionThatLogoutEnds() {
        String session = sessionOf(login("ana@example.com", "secret-123").expectStatus().isNoContent());

        me(session).expectStatus().isOk().expectBody()
                .jsonPath("$.email").isEqualTo("ana@example.com")
                .jsonPath("$.role").isEqualTo("CUSTOMER");
        client.get().uri("/api/users").cookie(SESSION, session).exchange().expectStatus().isForbidden();

        client.mutateWith(csrf()).post().uri("/logout").cookie(SESSION, session).exchange()
                .expectStatus().isNoContent();
        me(session).expectStatus().isUnauthorized();
    }

    @Test
    void explainsWhyLoginWasRefused() {
        login("ana@example.com", "wrong").expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.error").isEqualTo("Wrong email or password.");
        login("old@example.com", "secret-123").expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.error").isEqualTo("This account is deactivated.");
        login("broken@example.com", "secret-123").expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        client.mutateWith(csrf()).post().uri("/api/login").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void loginAndSignUpNeedTheCsrfToken() {
        client.post().uri("/api/login").body(form("ana@example.com", "secret-123"))
                .exchange().expectStatus().isForbidden();
        client.post().uri("/api/sign-up").exchange().expectStatus().isForbidden();
        client.mutateWith(csrf()).post().uri("/api/sign-up").exchange().expectStatus().isCreated();
    }

    @Test
    void aFirstGoogleSignInEndsThePasswordSessions() {
        String first = sessionOf(login("ana@example.com", "secret-123"));
        String second = sessionOf(login("ana@example.com", "secret-123"));
        assertThat(first).isNotEqualTo(second);

        google.endPasswordSessions(new Account(2L, "ana@example.com", "Ana", "CUSTOMER", "ACTIVE")).block();

        me(first).expectStatus().isUnauthorized();
        me(second).expectStatus().isUnauthorized();
    }

    private WebTestClient.ResponseSpec login(String email, String password) {
        return client.mutateWith(csrf()).post().uri("/api/login").body(form(email, password)).exchange();
    }

    private static BodyInserters.FormInserter<String> form(String email, String password) {
        return BodyInserters.fromFormData("username", email).with("password", password);
    }

    private WebTestClient.ResponseSpec me(String session) {
        return client.get().uri("/api/me").cookie(SESSION, session).exchange();
    }

    private static String sessionOf(WebTestClient.ResponseSpec response) {
        return response.returnResult(Void.class).getResponseCookies().getFirst(SESSION).getValue();
    }
}
