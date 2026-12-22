package com.example.shop.order.model;

public enum OrderStatus {
    /** Saved, waiting for inventory-service to reserve stock. */
    PENDING,
    CONFIRMED,
    REJECTED
}
