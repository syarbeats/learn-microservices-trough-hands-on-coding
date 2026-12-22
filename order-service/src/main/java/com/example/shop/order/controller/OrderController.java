package com.example.shop.order.controller;

import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.shop.order.client.ProductClient.UnknownProductException;
import com.example.shop.order.dto.PlaceOrderRequest;
import com.example.shop.order.model.CustomerOrder;
import com.example.shop.order.service.OrderService;

@Tag(name = "Orders")
@RestController
@RequestMapping("/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    /** Returns 202: the order is PENDING until inventory-service answers over the broker. */
    @Operation(summary = "Place an order",
            description = "The order starts as PENDING. Get it again to see whether it was CONFIRMED or REJECTED.")
    @ApiResponse(responseCode = "202", description = "Order accepted, waiting for stock", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid request or unknown product", content = @Content)
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public CustomerOrder place(@Parameter(hidden = true) @RequestHeader("X-User-Email") String email,
                               @Valid @RequestBody PlaceOrderRequest request) {
        return orderService.placeOrder(email, request);
    }

    @Operation(summary = "List your orders, or every order for an admin")
    @GetMapping
    public List<CustomerOrder> all(@Parameter(hidden = true) @RequestHeader("X-User-Email") String email,
                                   @Parameter(hidden = true) @RequestHeader("X-User-Role") String role) {
        return isAdmin(role) ? orderService.findAll() : orderService.findByCustomerEmail(email);
    }

    @Operation(summary = "Get an order by id")
    @ApiResponse(responseCode = "200", description = "The order", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "You have no order with this id", content = @Content)
    @GetMapping("/{id}")
    public ResponseEntity<CustomerOrder> one(@PathVariable Long id,
                                             @Parameter(hidden = true) @RequestHeader("X-User-Email") String email,
                                             @Parameter(hidden = true) @RequestHeader("X-User-Role") String role) {
        return ResponseEntity.of(orderService.findById(id)
                .filter(order -> isAdmin(role) || order.getCustomerEmail().equals(email)));
    }

    /** The gateway sets both headers from the session, after removing any the client sent. */
    private static boolean isAdmin(String role) {
        return "ADMIN".equals(role);
    }

    @ExceptionHandler(UnknownProductException.class)
    public ResponseEntity<Map<String, String>> unknownProduct(UnknownProductException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }
}
