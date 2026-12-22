package com.example.shop.inventory.config;

import java.util.List;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import com.example.shop.inventory.model.StockItem;
import com.example.shop.inventory.repository.StockItemRepository;

/** Seeds stock for product ids 1-4 on first start. Product 4 starts with only 2 units. */
@Component
public class DataSeeder implements CommandLineRunner {

    private final StockItemRepository stock;

    public DataSeeder(StockItemRepository stock) {
        this.stock = stock;
    }

    @Override
    public void run(String... args) {
        if (stock.count() > 0) {
            return;
        }
        stock.saveAll(List.of(
                new StockItem(1L, 50),
                new StockItem(2L, 100),
                new StockItem(3L, 10),
                new StockItem(4L, 2)));
    }
}
