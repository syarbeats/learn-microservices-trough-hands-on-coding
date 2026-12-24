package com.example.shop.order.service;

import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.shop.order.client.ProductClient;
import com.example.shop.order.dto.PlaceOrderRequest;
import com.example.shop.order.events.OrderPlacedEvent;
import com.example.shop.order.events.OrderStatusEvent;
import com.example.shop.order.events.StockResultEvent;
import com.example.shop.order.model.CustomerOrder;
import com.example.shop.order.model.OrderLine;
import com.example.shop.order.model.OrderStatus;
import com.example.shop.order.repository.OrderRepository;

/**
 * Order flow (a small choreography saga):
 * <ol>
 *   <li>POST /orders: look up prices in product-service (sync, load-balanced), save as PENDING,
 *       publish {@code order.placed}.</li>
 *   <li>inventory-service reserves stock and publishes {@code stock.result}.</li>
 *   <li>{@link #applyStockResult} marks the order CONFIRMED or REJECTED and publishes
 *       {@code order.status}, which notification-service picks up.</li>
 * </ol>
 */
@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orders;
    private final ProductClient productClient;
    private final StreamBridge streamBridge;

    public OrderService(OrderRepository orders, ProductClient productClient, StreamBridge streamBridge) {
        this.orders = orders;
        this.productClient = productClient;
        this.streamBridge = streamBridge;
    }

    public List<CustomerOrder> findAll() {
        return orders.findAll();
    }

    public List<CustomerOrder> findByCustomerEmail(String email) {
        return orders.findByCustomerEmail(email);
    }

    public Optional<CustomerOrder> findById(Long id) {
        return orders.findById(id);
    }

    @Transactional
    public CustomerOrder placeOrder(String customerEmail, PlaceOrderRequest request) {
        List<OrderLine> lines = request.items().stream()
                .map(item -> {
                    ProductClient.ProductDto product = productClient.getProduct(item.productId());
                    return new OrderLine(product.id(), product.name(), product.price(), item.quantity());
                })
                .toList();

        // owasp-ignore-next-line A09:2021-003 -- logged below
        CustomerOrder order = orders.save(new CustomerOrder(customerEmail, lines));

        // Simplification: in production use a transactional outbox so the DB write and the
        // message can't get out of sync if the broker is down.
        OrderPlacedEvent event = new OrderPlacedEvent(order.getId(), order.getCustomerEmail(),
                lines.stream().map(l -> new OrderPlacedEvent.Line(l.getProductId(), l.getQuantity())).toList());
        streamBridge.send("orderPlaced-out-0", event);
        log.info("Order {} placed, total {}", order.getId(), order.getTotal());
        return order;
    }

    @Transactional
    public void applyStockResult(StockResultEvent result) {
        orders.findById(result.orderId()).ifPresentOrElse(order -> {
            if (order.getStatus() != OrderStatus.PENDING) {
                return; // already handled (messages can be redelivered)
            }
            if (result.reserved()) {
                order.confirm();
            } else {
                order.reject(result.reason());
            }
            log.info("Order {} is now {}", order.getId(), order.getStatus());
            streamBridge.send("orderStatus-out-0", new OrderStatusEvent(order.getId(), order.getCustomerEmail(),
                    order.getStatus().name(), order.getStatusReason(), order.getTotal()));
        }, () -> log.warn("Stock result for unknown order {}", result.orderId()));
    }
}
