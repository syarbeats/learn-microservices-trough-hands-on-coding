package com.example.shop.order.events;

import java.util.List;

/** Published to the {@code order.placed} exchange; inventory-service reserves stock for it. */
public record OrderPlacedEvent(Long orderId, String customerEmail, List<Line> lines) {

    public record Line(Long productId, int quantity) {
    }
}
