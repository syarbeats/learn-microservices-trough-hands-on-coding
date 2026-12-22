package com.example.shop.notification;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.cloud.stream.binder.test.EnableTestBinder;
import org.springframework.cloud.stream.binder.test.InputDestination;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.example.shop.notification.events.OrderStatusEvent;

/** order.status message in (test binder instead of RabbitMQ), notification visible over REST. */
@SpringBootTest
@AutoConfigureMockMvc
@EnableTestBinder
@ActiveProfiles("test")
class NotificationIntegrationTest {

    @Autowired
    InputDestination input;

    @Autowired
    MockMvc mvc;

    @Test
    void confirmedOrderProducesAThankYouMail() throws Exception {
        input.send(MessageBuilder.withPayload(
                new OrderStatusEvent(7L, "ana@example.com", "CONFIRMED", null, new BigDecimal("209.30"))).build(),
                "order.status");

        mvc.perform(get("/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].to").value("ana@example.com"))
                .andExpect(jsonPath("$[0].subject").value("Order #7 confirmed"))
                .andExpect(jsonPath("$[0].body").value(containsString("209.30")));
    }

    @Test
    void rejectedOrderExplainsWhy() throws Exception {
        input.send(MessageBuilder.withPayload(
                new OrderStatusEvent(8L, "bo@example.com", "REJECTED", "Insufficient stock for product 4",
                        new BigDecimal("595.00"))).build(),
                "order.status");

        mvc.perform(get("/notifications"))
                .andExpect(jsonPath("$[0].subject").value("Order #8 rejected"))
                .andExpect(jsonPath("$[0].body").value(containsString("Insufficient stock")));
    }

    @Test
    void servesApiDocsAndSwaggerUi() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Notification Service"))
                .andExpect(jsonPath("$.servers[0].url").value("http://localhost"))
                .andExpect(jsonPath("$.paths['/notifications'].get.summary").exists());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }

    @Test
    void apiDocsUseTheGatewayPrefixWhenForwarded() throws Exception {
        mvc.perform(get("/v3/api-docs").header("X-Api-Prefix", "/api"))
                .andExpect(jsonPath("$.servers[0].url").value("/api"));
    }
}
