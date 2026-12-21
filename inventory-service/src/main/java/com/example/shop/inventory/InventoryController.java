package com.example.shop.inventory;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/inventory")
public class InventoryController {

    private final StockItemRepository stock;

    public InventoryController(StockItemRepository stock) {
        this.stock = stock;
    }

    @GetMapping
    public List<StockItem> all() {
        return stock.findAll();
    }

    @GetMapping("/{productId}")
    public ResponseEntity<StockItem> one(@PathVariable Long productId) {
        return ResponseEntity.of(stock.findById(productId));
    }

    /** Set the stock level, e.g. PUT /inventory/3?quantity=0 to see an order get rejected. */
    @PutMapping("/{productId}")
    @Transactional
    public StockItem set(@PathVariable Long productId, @RequestParam int quantity) {
        StockItem item = stock.findById(productId).orElseGet(() -> new StockItem(productId, 0));
        item.setQuantity(quantity);
        return stock.save(item);
    }
}
