package com.example.shop.order;

import java.util.List;
import java.util.Map;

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
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public CustomerOrder place(@Valid @RequestBody PlaceOrderRequest request) {
        return orderService.placeOrder(request);
    }

    @GetMapping
    public List<CustomerOrder> all() {
        return orders.findAll();
    }

    @GetMapping("/{id}")
    public ResponseEntity<CustomerOrder> one(@PathVariable Long id) {
        return ResponseEntity.of(orders.findById(id));
    }

    @ExceptionHandler(UnknownProductException.class)
    public ResponseEntity<Map<String, String>> unknownProduct(UnknownProductException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }
}
