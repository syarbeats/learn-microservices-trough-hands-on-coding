package com.example.shop.order.messaging;

import java.util.function.Consumer;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.example.shop.order.events.StockResultEvent;
import com.example.shop.order.service.OrderService;

/** Binds to {@code stockResult-in-0} (stock.result exchange, queue group order-service). */
@Configuration
public class StockResultListener {

    @Bean
    public Consumer<StockResultEvent> stockResult(OrderService orderService) {
        return orderService::applyStockResult;
    }
}
