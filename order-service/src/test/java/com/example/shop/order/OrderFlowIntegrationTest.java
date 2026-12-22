package com.example.shop.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.cloud.stream.binder.test.EnableTestBinder;
import org.springframework.cloud.stream.binder.test.InputDestination;
import org.springframework.cloud.stream.binder.test.OutputDestination;
import org.springframework.http.MediaType;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.example.shop.order.client.ProductClient;
import com.example.shop.order.client.ProductClient.ProductDto;
import com.example.shop.order.client.ProductClient.UnknownProductException;
import com.example.shop.order.events.StockResultEvent;
import com.example.shop.order.model.OrderStatus;
import com.example.shop.order.repository.OrderRepository;

/**
 * The whole order-service side of the saga: REST in, order.placed out, stock.result in,
 * order.status out. product-service is mocked, RabbitMQ is replaced by the test binder,
 * Postgres is real (Testcontainers).
 */
@SpringBootTest
@AutoConfigureMockMvc
@EnableTestBinder
@ActiveProfiles("test")
@Testcontainers
class OrderFlowIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Autowired
    MockMvc mvc;
    @Autowired
    InputDestination input;
    @Autowired
    OutputDestination output;
    @Autowired
    OrderRepository orders;

    @MockitoBean
    ProductClient productClient;

    @BeforeEach
    void setUp() {
        output.clear();
        when(productClient.getProduct(1L)).thenReturn(new ProductDto(1L, "KB-001", "Keyboard", new BigDecimal("89.90")));
        when(productClient.getProduct(99L)).thenThrow(new UnknownProductException(99L));
    }

    @Test
    void orderIsPendingThenConfirmedWhenStockIsReserved() throws Exception {
        long id = placeOrder();

        String placed = receive("order.placed");
        assertThat(placed).contains("\"orderId\":" + id).contains("\"productId\":1");

        input.send(MessageBuilder.withPayload(new StockResultEvent(id, true, null)).build(), "stock.result");

        assertThat(orders.findById(id).orElseThrow().getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(receive("order.status")).contains("\"status\":\"CONFIRMED\"");
    }

    @Test
    void orderIsRejectedWhenStockIsNotAvailable() throws Exception {
        long id = placeOrder();

        input.send(MessageBuilder.withPayload(new StockResultEvent(id, false, "Insufficient stock")).build(),
                "stock.result");

        mvc.perform(get("/orders/{id}", id).header("X-User-Email", "ana@example.com").header("X-User-Role", "CUSTOMER"))
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.statusReason").value("Insufficient stock"));
    }

    @Test
    void customersOnlySeeTheirOwnOrders() throws Exception {
        long id = placeOrder();

        mvc.perform(get("/orders/{id}", id).header("X-User-Email", "bo@example.com").header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/orders").header("X-User-Email", "bo@example.com").header("X-User-Role", "CUSTOMER"))
                .andExpect(jsonPath("$").isEmpty());
        mvc.perform(get("/orders/{id}", id).header("X-User-Email", "admin@example.com").header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk());
    }

    @Test
    void unknownProductIs400() throws Exception {
        mvc.perform(post("/orders").header("X-User-Email", "ana@example.com").contentType(MediaType.APPLICATION_JSON).content("""
                        {"items":[{"productId":99,"quantity":1}]}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Unknown product 99"));
    }

    @Test
    void invalidRequestIs400() throws Exception {
        mvc.perform(post("/orders").header("X-User-Email", "ana@example.com").contentType(MediaType.APPLICATION_JSON).content("""
                        {"items":[]}"""))
                .andExpect(status().isBadRequest());
    }

    @Test
    void servesApiDocsAndSwaggerUi() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Order Service"))
                .andExpect(jsonPath("$.servers[0].url").value("http://localhost"))
                .andExpect(jsonPath("$.paths['/orders'].post.summary").exists());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }

    @Test
    void apiDocsUseTheGatewayPrefixWhenForwarded() throws Exception {
        mvc.perform(get("/v3/api-docs").header("X-Api-Prefix", "/api"))
                .andExpect(jsonPath("$.servers[0].url").value("/api"));
    }

    private long placeOrder() throws Exception {
        String body = mvc.perform(post("/orders").header("X-User-Email", "ana@example.com").contentType(MediaType.APPLICATION_JSON).content("""
                        {"items":[{"productId":1,"quantity":2}]}"""))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.total").value(179.80))
                .andReturn().getResponse().getContentAsString();
        return Long.parseLong(body.replaceAll(".*\"id\":(\\d+).*", "$1"));
    }

    private String receive(String destination) {
        Message<byte[]> message = output.receive(5000, destination);
        assertThat(message).as("message on " + destination).isNotNull();
        return new String(message.getPayload(), StandardCharsets.UTF_8);
    }
}
