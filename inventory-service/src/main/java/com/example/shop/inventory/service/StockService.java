package com.example.shop.inventory.service;

import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.shop.inventory.events.OrderPlacedEvent;
import com.example.shop.inventory.events.StockResultEvent;
import com.example.shop.inventory.model.StockItem;
import com.example.shop.inventory.repository.StockItemRepository;

@Service
public class StockService {

    private static final Logger log = LoggerFactory.getLogger(StockService.class);

    private final StockItemRepository stock;

    public StockService(StockItemRepository stock) {
        this.stock = stock;
    }

    public List<StockItem> findAll() {
        return stock.findAll();
    }

    public Optional<StockItem> findById(Long productId) {
        return stock.findById(productId);
    }

    /** Creates the stock item if the product has none yet. */
    @Transactional
    public StockItem setQuantity(Long productId, int quantity) {
        StockItem item = stock.findById(productId).orElseGet(() -> new StockItem(productId, 0));
        log.info("Stock of product {} set from {} to {}", productId, item.getQuantity(), quantity);
        item.setQuantity(quantity);
        // owasp-ignore-next-line A09:2021-003 -- logged above
        return stock.save(item);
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
