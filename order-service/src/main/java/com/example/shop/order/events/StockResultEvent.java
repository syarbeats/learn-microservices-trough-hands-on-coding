package com.example.shop.order.events;

/** Consumed from the {@code stock.result} exchange. */
public record StockResultEvent(Long orderId, boolean reserved, String reason) {
}
