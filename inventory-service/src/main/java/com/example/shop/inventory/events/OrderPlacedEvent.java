package com.example.shop.inventory.events;

import java.util.List;

/**
 * Consumed from the {@code order.placed} exchange.
 * Each service keeps its own copy of the event contract (no shared library), so services can be
 * released independently. Only the JSON shape has to stay compatible.
 */
public record OrderPlacedEvent(Long orderId, String customerEmail, List<Line> lines) {

    public record Line(Long productId, int quantity) {
    }
}
