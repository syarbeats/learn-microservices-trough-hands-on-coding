package com.example.shop.inventory.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "stock_items")
public class StockItem {

    @Id
    private Long productId;

    private int quantity;

    /** Optimistic locking: two concurrent reservations can't both take the last unit. */
    @Version
    private long version;

    protected StockItem() {
    }

    public StockItem(Long productId, int quantity) {
        this.productId = productId;
        this.quantity = quantity;
    }

    public boolean canReserve(int amount) {
        return quantity >= amount;
    }

    public void reserve(int amount) {
        if (!canReserve(amount)) {
            throw new IllegalStateException("Not enough stock for product " + productId);
        }
        quantity -= amount;
    }

    public Long getProductId() { return productId; }
    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }
}
