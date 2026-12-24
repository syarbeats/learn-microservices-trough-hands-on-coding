package com.example.shop.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.cloud.stream.binder.test.EnableTestBinder;
import org.springframework.cloud.stream.binder.test.InputDestination;
import org.springframework.cloud.stream.binder.test.OutputDestination;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.example.shop.inventory.events.OrderPlacedEvent;
import com.example.shop.inventory.repository.StockItemRepository;

/**
 * Sends an {@code order.placed} message through the real function binding and checks the
 * {@code stock.result} reply and the database. The Spring Cloud Stream test binder replaces
 * RabbitMQ; Postgres is real (Testcontainers).
 */
@SpringBootTest
@AutoConfigureMockMvc
@EnableTestBinder
@ActiveProfiles("test")
@Testcontainers
class InventoryMessagingIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Autowired
    InputDestination input;

    @Autowired
    OutputDestination output;

    @Autowired
    StockItemRepository stock;

    @Autowired
    MockMvc mvc;

    @Test
    void reservesStockAndRepliesOnStockResult() {
        int before = stock.findById(2L).orElseThrow().getQuantity();

        send(new OrderPlacedEvent(100L, "ana@example.com", List.of(new OrderPlacedEvent.Line(2L, 3))));

        String reply = receive();
        assertThat(reply).contains("\"orderId\":100").contains("\"reserved\":true");
        assertThat(stock.findById(2L).orElseThrow().getQuantity()).isEqualTo(before - 3);
    }

    @Test
    void rejectsWhenStockIsInsufficient() {
        send(new OrderPlacedEvent(101L, "bo@example.com", List.of(new OrderPlacedEvent.Line(4L, 500))));

        assertThat(receive()).contains("\"orderId\":101").contains("\"reserved\":false");
    }

    @Test
    void onlyAdminsSetStock() throws Exception {
        mvc.perform(put("/inventory/3?quantity=7")).andExpect(status().isForbidden());
        mvc.perform(put("/inventory/3?quantity=7").header("X-User-Role", "CUSTOMER")).andExpect(status().isForbidden());
        mvc.perform(put("/inventory/3?quantity=7").header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value(7));
        mvc.perform(get("/inventory/3")).andExpect(jsonPath("$.quantity").value(7));
    }

    @Test
    void servesApiDocsAndSwaggerUi() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Inventory Service"))
                .andExpect(jsonPath("$.servers[0].url").value("http://localhost"))
                .andExpect(jsonPath("$.paths['/inventory/{productId}'].put.summary").exists());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }

    @Test
    void apiDocsUseTheGatewayPrefixWhenForwarded() throws Exception {
        mvc.perform(get("/v3/api-docs").header("X-Api-Prefix", "/api"))
                .andExpect(jsonPath("$.servers[0].url").value("/api"));
    }

    private void send(OrderPlacedEvent event) {
        input.send(MessageBuilder.withPayload(event).build(), "order.placed");
    }

    private String receive() {
        Message<byte[]> message = output.receive(5000, "stock.result");
        assertThat(message).as("message on stock.result").isNotNull();
        return new String(message.getPayload(), StandardCharsets.UTF_8);
    }
}
