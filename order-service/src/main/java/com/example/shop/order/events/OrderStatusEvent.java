package com.example.shop.order.events;

import java.math.BigDecimal;

/** Published to the {@code order.status} exchange once the order is confirmed or rejected. */
public record OrderStatusEvent(Long orderId, String customerEmail, String status, String reason, BigDecimal total) {
}
