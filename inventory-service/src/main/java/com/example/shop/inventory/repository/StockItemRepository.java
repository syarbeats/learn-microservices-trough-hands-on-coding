package com.example.shop.inventory.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.shop.inventory.model.StockItem;

public interface StockItemRepository extends JpaRepository<StockItem, Long> {
}
