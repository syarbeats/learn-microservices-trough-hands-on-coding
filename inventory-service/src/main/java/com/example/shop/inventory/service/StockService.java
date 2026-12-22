package com.example.shop.inventory.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.shop.inventory.events.OrderPlacedEvent;
import com.example.shop.inventory.events.StockResultEvent;
import com.example.shop.inventory.model.StockItem;
import com.example.shop.inventory.repository.StockItemRepository;

@Service
public class StockService {

    private final StockItemRepository stock;

    public StockService(StockItemRepository stock) {
        this.stock = stock;
    }

    /** All-or-nothing: either every line is reserved or nothing changes. */
    @Transactional
    public StockResultEvent reserve(OrderPlacedEvent event) {
        for (OrderPlacedEvent.Line line : event.lines()) {
            StockItem item = stock.findById(line.productId()).orElse(null);
            if (item == null || !item.canReserve(line.quantity())) {
                return new StockResultEvent(event.orderId(), false,
                        "Insufficient stock for product " + line.productId());
            }
        }
        for (OrderPlacedEvent.Line line : event.lines()) {
            stock.findById(line.productId()).orElseThrow().reserve(line.quantity());
        }
        return new StockResultEvent(event.orderId(), true, null);
    }
}
