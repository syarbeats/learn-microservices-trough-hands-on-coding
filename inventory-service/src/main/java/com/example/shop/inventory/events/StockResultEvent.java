package com.example.shop.inventory.events;

/** Published to the {@code stock.result} exchange. */
public record StockResultEvent(Long orderId, boolean reserved, String reason) {
}
