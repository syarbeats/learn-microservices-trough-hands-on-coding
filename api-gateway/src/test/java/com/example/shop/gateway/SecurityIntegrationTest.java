package com.example.shop.gateway;

import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockAuthentication;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

/** Who may call what, with a fake backend that echoes the user headers it received. */
@SpringBootTest
@AutoConfigureWebTestClient
@ActiveProfiles("test")
class SecurityIntegrationTest {

    static final DisposableServer backend = HttpServer.create().port(0)
            .handle((request, response) -> response.header("Content-Type", "application/json")
                    .sendString(Mono.just("{\"email\":\"" + request.requestHeaders().get("X-User-Email")
                            + "\",\"role\":\"" + request.requestHeaders().get("X-User-Role") + "\"}")))
            .bindNow();

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) {
        for (String service : new String[] {"product-service", "order-service", "user-service"}) {
            registry.add("spring.cloud.discovery.client.simple.instances." + service + "[0].uri",
                    () -> "http://localhost:" + backend.port());
        }
    }

    @AfterAll
    static void stopBackend() {
        backend.disposeNow();
    }

    @Autowired
    WebTestClient client;

    @Test
    void anyoneCanBrowseButNotPretendToBeSomeone() {
        client.get().uri("/api/products").header("X-User-Email", "admin@example.com").header("X-User-Role", "ADMIN")
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.email").isEqualTo("null").jsonPath("$.role").isEqualTo("null");
    }

    @Test
    void anonymousCallsAre401() {
        client.get().uri("/api/me").exchange().expectStatus().isUnauthorized();
        client.get().uri("/api/orders").exchange().expectStatus().isUnauthorized();
        client.get().uri("/api/users").exchange().expectStatus().isUnauthorized();
        client.mutateWith(csrf()).post().uri("/api/products").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void customersCanOrderButNotRunTheShop() {
        WebTestClient customer = client.mutateWith(mockAuthentication(TestUsers.signedIn("ana@example.com", "CUSTOMER")));

        customer.mutateWith(csrf()).post().uri("/api/orders").header("X-User-Role", "ADMIN")
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.email").isEqualTo("ana@example.com").jsonPath("$.role").isEqualTo("CUSTOMER");
        customer.get().uri("/api/me").exchange().expectBody().jsonPath("$.email").isEqualTo("ana@example.com");
        customer.get().uri("/api/users").exchange().expectStatus().isForbidden();
        customer.mutateWith(csrf()).post().uri("/api/products").exchange().expectStatus().isForbidden();
    }

    @Test
    void changesWithoutTheCsrfTokenAreRefused() {
        client.mutateWith(mockAuthentication(TestUsers.signedIn("ana@example.com", "CUSTOMER")))
                .post().uri("/api/orders").exchange().expectStatus().isForbidden();
    }

    @Test
    void nobodyReachesInternalEndpoints() {
        WebTestClient admin = client.mutateWith(mockAuthentication(TestUsers.signedIn("admin@example.com", "ADMIN")));
        admin.mutateWith(csrf()).post().uri("/internal/google-sign-in").exchange().expectStatus().isForbidden();
        admin.mutateWith(csrf()).post().uri("/api/internal/google-sign-in").exchange().expectStatus().isNotFound();
    }

    @Test
    void signInStartsAtGoogle() {
        client.get().uri("/oauth2/authorization/google").exchange()
                .expectStatus().isFound()
                .expectHeader().value("Location", location -> org.assertj.core.api.Assertions.assertThat(location)
                        .startsWith("https://accounts.google.com/o/oauth2/v2/auth")
                        .contains("redirect_uri=http://localhost:5173/login/oauth2/code/google"));
    }
}
