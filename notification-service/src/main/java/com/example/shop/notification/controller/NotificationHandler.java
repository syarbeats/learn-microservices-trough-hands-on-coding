package com.example.shop.notification.controller;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.function.Consumer;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.shop.notification.events.OrderStatusEvent;

/**
 * Pretends to e-mail the customer when an order is confirmed or rejected. The mail provider
 * API key is a secret served from Vault (secret/notification-service) via the Config Server.
 */
@Tag(name = "Notifications")
@Configuration
@RestController
public class NotificationHandler {

    private static final Logger log = LoggerFactory.getLogger(NotificationHandler.class);
    private final Deque<Notification> sent = new ConcurrentLinkedDeque<>();

    @Value("${notification.sender}")
    private String sender;

    @Value("${notification.mail.api-key:missing}")
    private String apiKey;

    @Bean
    public Consumer<OrderStatusEvent> orderStatus() {
        return event -> {
            String subject = "Order #" + event.orderId() + " " + event.status().toLowerCase();
            String body = "CONFIRMED".equals(event.status())
                    ? "Thanks! Your order total is " + event.total() + "."
                    : "Sorry, we could not fulfil your order: " + event.reason();
            log.info("Mail from {} to {} [api key {}]: {} - {}", sender, event.customerEmail(),
                    mask(apiKey), subject, body);
            sent.addFirst(new Notification(event.customerEmail(), subject, body, Instant.now()));
            while (sent.size() > 50) {
                sent.removeLast();
            }
        };
    }

    @Operation(summary = "List the last 50 e-mails, newest first")
    @GetMapping("/notifications")
    public List<Notification> recent() {
        return Collections.unmodifiableList(new ArrayList<>(sent));
    }

    private static String mask(String value) {
        return value.length() <= 4 ? "****" : "****" + value.substring(value.length() - 4);
    }

    public record Notification(String to, String subject, String body, Instant sentAt) {
    }
}
