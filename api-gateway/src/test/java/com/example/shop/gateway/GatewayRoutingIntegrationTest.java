package com.example.shop.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.InstanceOfAssertFactories.LIST;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockAuthentication;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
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

import com.example.shop.gateway.filter.RequestLoggingFilter;

/**
 * Runs the gateway with the real routes from config-repo/api-gateway.yml. Eureka is replaced by
 * the "simple" discovery client, which points every service name at a tiny fake backend that
 * echoes the path, correlation id and path prefix it received.
 */
@SpringBootTest
@AutoConfigureWebTestClient
@ActiveProfiles("test")
class GatewayRoutingIntegrationTest {

    static final DisposableServer backend = HttpServer.create()
            .port(0)
            .handle((request, response) -> response
                    .header("Content-Type", "application/json")
                    .sendString(Mono.just("{\"path\":\"" + request.uri() + "\",\"correlationId\":\""
                            + request.requestHeaders().get(RequestLoggingFilter.CORRELATION_HEADER) + "\",\"prefix\":\""
                            + request.requestHeaders().get("X-Api-Prefix") + "\"}")))
            .bindNow();

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) {
        String uri = "http://localhost:" + backend.port();
        for (String service : new String[] {"product-service", "inventory-service", "order-service",
                "notification-service", "user-service"}) {
            registry.add("spring.cloud.discovery.client.simple.instances." + service + "[0].uri", () -> uri);
        }
    }

    @AfterAll
    static void stopBackend() {
        backend.disposeNow();
    }

    @Autowired
    WebTestClient client;

    /** Signed in as an admin; the anonymous and customer cases are in SecurityIntegrationTest. */
    @BeforeEach
    void signIn() {
        client = client.mutateWith(mockAuthentication(TestUsers.signedIn("admin@example.com", "ADMIN")));
    }

    @Test
    void stripsTheApiPrefixBeforeForwarding() {
        client.get().uri("/api/products/1").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.path").isEqualTo("/products/1");

        client.get().uri("/api/orders").exchange()
                .expectBody().jsonPath("$.path").isEqualTo("/orders");

        client.get().uri("/api/inventory/3").exchange()
                .expectBody().jsonPath("$.path").isEqualTo("/inventory/3");

        client.get().uri("/api/notifications").exchange()
                .expectBody().jsonPath("$.path").isEqualTo("/notifications");

        client.get().uri("/api/users/2").exchange()
                .expectBody().jsonPath("$.path").isEqualTo("/users/2");
    }

    @Test
    void addsACorrelationIdForDownstreamAndClient() {
        client.get().uri("/api/products").exchange()
                .expectHeader().exists(RequestLoggingFilter.CORRELATION_HEADER)
                .expectBody().jsonPath("$.correlationId").value(id -> assertThat(id.toString()).hasSize(36));
    }

    @Test
    void keepsACorrelationIdSentByTheClient() {
        client.get().uri("/api/products").header(RequestLoggingFilter.CORRELATION_HEADER, "abc-123").exchange()
                .expectHeader().valueEquals(RequestLoggingFilter.CORRELATION_HEADER, "abc-123")
                .expectBody().jsonPath("$.correlationId").isEqualTo("abc-123");
    }

    @Test
    void unknownPathsAre404() {
        client.get().uri("/api/unknown").exchange().expectStatus().isNotFound();
    }

    @Test
    void swaggerUiListsTheDocsOfEveryService() {
        client.get().uri("/swagger-ui/index.html").exchange().expectStatus().isOk();

        client.get().uri("/v3/api-docs/swagger-config").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.urls[*].url").value(urls -> assertThat(urls).asInstanceOf(LIST)
                        .containsExactlyInAnyOrder("/api-docs/product-service", "/api-docs/inventory-service",
                                "/api-docs/order-service", "/api-docs/notification-service", "/api-docs/user-service"));
    }

    @Test
    void forwardsDocsRequestsWithTheApiPrefix() {
        for (String service : new String[] {"product-service", "inventory-service", "order-service",
                "notification-service", "user-service"}) {
            client.get().uri("/api-docs/" + service).exchange()
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.path").isEqualTo("/v3/api-docs")
                    .jsonPath("$.prefix").isEqualTo("/api");
        }
    }
}
