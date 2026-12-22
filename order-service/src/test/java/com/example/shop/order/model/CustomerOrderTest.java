package com.example.shop.order.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

class CustomerOrderTest {

    @Test
    void totalIsTheSumOfAllLines() {
        CustomerOrder order = new CustomerOrder("ana@example.com", List.of(
                new OrderLine(1L, "Keyboard", new BigDecimal("89.90"), 2),
                new OrderLine(2L, "Mouse", new BigDecimal("29.50"), 1)));

        assertThat(order.getTotal()).isEqualByComparingTo("209.30");
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING);
    }

    @Test
    void rejectingKeepsTheReasonAndConfirmingClearsIt() {
        CustomerOrder order = new CustomerOrder("ana@example.com",
                List.of(new OrderLine(1L, "Keyboard", BigDecimal.TEN, 1)));

        order.reject("Insufficient stock");
        assertThat(order.getStatus()).isEqualTo(OrderStatus.REJECTED);
        assertThat(order.getStatusReason()).isEqualTo("Insufficient stock");

        order.confirm();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(order.getStatusReason()).isNull();
    }
}
