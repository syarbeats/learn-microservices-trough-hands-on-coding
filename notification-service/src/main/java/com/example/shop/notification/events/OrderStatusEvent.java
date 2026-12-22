package com.example.shop.notification.events;

import java.math.BigDecimal;

/** Consumed from the {@code order.status} exchange (own copy of the contract). */
public record OrderStatusEvent(Long orderId, String customerEmail, String status, String reason, BigDecimal total) {
}
