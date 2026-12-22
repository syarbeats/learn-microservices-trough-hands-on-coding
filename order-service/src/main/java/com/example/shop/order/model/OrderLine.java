package com.example.shop.order.model;

import java.math.BigDecimal;

import jakarta.persistence.Embeddable;

@Embeddable
public class OrderLine {

    private Long productId;
    private String productName;
    private BigDecimal unitPrice;
    private int quantity;

    protected OrderLine() {
    }

    public OrderLine(Long productId, String productName, BigDecimal unitPrice, int quantity) {
        this.productId = productId;
        this.productName = productName;
        this.unitPrice = unitPrice;
        this.quantity = quantity;
    }

    public BigDecimal lineTotal() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }

    public Long getProductId() { return productId; }
    public String getProductName() { return productName; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public int getQuantity() { return quantity; }
}
