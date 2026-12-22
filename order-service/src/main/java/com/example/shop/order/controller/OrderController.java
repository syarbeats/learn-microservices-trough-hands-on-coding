package com.example.shop.order.controller;

import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.shop.order.client.ProductClient.UnknownProductException;
import com.example.shop.order.dto.PlaceOrderRequest;
import com.example.shop.order.model.CustomerOrder;
import com.example.shop.order.repository.OrderRepository;
import com.example.shop.order.service.OrderService;

@Tag(name = "Orders")
@RestController
@RequestMapping("/orders")
public class OrderController {

    private final OrderService orderService;
    private final OrderRepository orders;

    public OrderController(OrderService orderService, OrderRepository orders) {
        this.orderService = orderService;
        this.orders = orders;
    }

    /** Returns 202: the order is PENDING until inventory-service answers over the broker. */
    @Operation(summary = "Place an order",
            description = "The order starts as PENDING. Get it again to see whether it was CONFIRMED or REJECTED.")
    @ApiResponse(responseCode = "202", description = "Order accepted, waiting for stock", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid request or unknown product", content = @Content)
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public CustomerOrder place(@Valid @RequestBody PlaceOrderRequest request) {
        return orderService.placeOrder(request);
    }

    @Operation(summary = "List all orders")
    @GetMapping
    public List<CustomerOrder> all() {
        return orders.findAll();
    }

    @Operation(summary = "Get an order by id")
    @ApiResponse(responseCode = "200", description = "The order", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "No order with this id", content = @Content)
    @GetMapping("/{id}")
    public ResponseEntity<CustomerOrder> one(@PathVariable Long id) {
        return ResponseEntity.of(orders.findById(id));
    }

    @ExceptionHandler(UnknownProductException.class)
    public ResponseEntity<Map<String, String>> unknownProduct(UnknownProductException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }
}
