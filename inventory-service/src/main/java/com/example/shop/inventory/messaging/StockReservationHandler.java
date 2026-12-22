package com.example.shop.inventory.messaging;

import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.example.shop.inventory.events.OrderPlacedEvent;
import com.example.shop.inventory.events.StockResultEvent;
import com.example.shop.inventory.service.StockService;

/**
 * Spring Cloud Stream function binding: {@code reserveStock-in-0} reads order.placed,
 * the return value goes to {@code reserveStock-out-0} (stock.result). See config-repo/inventory-service.yml.
 */
@Configuration
public class StockReservationHandler {

    private static final Logger log = LoggerFactory.getLogger(StockReservationHandler.class);

    @Bean
    public Function<OrderPlacedEvent, StockResultEvent> reserveStock(StockService stockService) {
        return event -> {
            StockResultEvent result = stockService.reserve(event);
            log.info("Order {} -> reserved={} {}", event.orderId(), result.reserved(),
                    result.reason() == null ? "" : "(" + result.reason() + ")");
            return result;
        };
    }
}
