package com.example.shop.inventory.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.shop.inventory.model.StockItem;
import com.example.shop.inventory.service.StockService;

@Tag(name = "Inventory")
@RestController
@RequestMapping("/inventory")
public class InventoryController {

    private final StockService stockService;

    public InventoryController(StockService stockService) {
        this.stockService = stockService;
    }

    @Operation(summary = "List all stock levels")
    @GetMapping
    public List<StockItem> all() {
        return stockService.findAll();
    }

    @Operation(summary = "Get the stock level of a product")
    @ApiResponse(responseCode = "200", description = "The stock level", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "No stock recorded for this product", content = @Content)
    @GetMapping("/{productId}")
    public ResponseEntity<StockItem> one(@PathVariable Long productId) {
        return ResponseEntity.of(stockService.findById(productId));
    }

    /** Set the stock level, e.g. PUT /inventory/3?quantity=0 to see an order get rejected. */
    @Operation(summary = "Set the stock level of a product",
            description = "Creates the stock item if the product has none yet. Set it to 0 to see an order get rejected.")
    @PutMapping("/{productId}")
    public StockItem set(@PathVariable Long productId, @RequestParam int quantity) {
        return stockService.setQuantity(productId, quantity);
    }
}
