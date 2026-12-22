package com.example.shop.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.stream.function.StreamBridge;

import com.example.shop.order.client.ProductClient;
import com.example.shop.order.client.ProductClient.ProductDto;
import com.example.shop.order.dto.PlaceOrderRequest;
import com.example.shop.order.events.OrderPlacedEvent;
import com.example.shop.order.events.OrderStatusEvent;
import com.example.shop.order.events.StockResultEvent;
import com.example.shop.order.model.CustomerOrder;
import com.example.shop.order.model.OrderLine;
import com.example.shop.order.model.OrderStatus;
import com.example.shop.order.repository.OrderRepository;

/** Unit test of the saga steps with every collaborator mocked. */
@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    OrderRepository orders;
    @Mock
    ProductClient products;
    @Mock
    StreamBridge bridge;

    OrderService service;

    @BeforeEach
    void setUp() {
        service = new OrderService(orders, products, bridge);
    }

    @Test
    void placeOrderPricesLinesFromProductServiceAndPublishesOrderPlaced() {
        when(products.getProduct(1L)).thenReturn(new ProductDto(1L, "KB-001", "Keyboard", new BigDecimal("89.90")));
        when(orders.save(any(CustomerOrder.class))).thenAnswer(inv -> inv.getArgument(0));

        CustomerOrder order = service.placeOrder("ana@example.com",
                new PlaceOrderRequest(List.of(new PlaceOrderRequest.Item(1L, 2))));

        assertThat(order.getTotal()).isEqualByComparingTo("179.80");
        assertThat(order.getLines()).singleElement()
                .satisfies(line -> assertThat(line.getProductName()).isEqualTo("Keyboard"));

        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(bridge).send(eq("orderPlaced-out-0"), event.capture());
        assertThat(event.getValue()).isInstanceOfSatisfying(OrderPlacedEvent.class,
                e -> assertThat(e.lines()).containsExactly(new OrderPlacedEvent.Line(1L, 2)));
    }

    @Test
    void stockReservedConfirmsTheOrderAndPublishesStatus() {
        CustomerOrder order = pendingOrder();
        when(orders.findById(7L)).thenReturn(Optional.of(order));

        service.applyStockResult(new StockResultEvent(7L, true, null));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(bridge).send(eq("orderStatus-out-0"), event.capture());
        assertThat(event.getValue()).isInstanceOfSatisfying(OrderStatusEvent.class,
                e -> assertThat(e.status()).isEqualTo("CONFIRMED"));
    }

    @Test
    void stockRejectedRejectsTheOrderWithTheReason() {
        CustomerOrder order = pendingOrder();
        when(orders.findById(7L)).thenReturn(Optional.of(order));

        service.applyStockResult(new StockResultEvent(7L, false, "Insufficient stock for product 4"));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.REJECTED);
        assertThat(order.getStatusReason()).contains("product 4");
    }

    @Test
    void redeliveredResultIsIgnoredOnceTheOrderIsDecided() {
        CustomerOrder order = pendingOrder();
        order.confirm();
        when(orders.findById(7L)).thenReturn(Optional.of(order));

        service.applyStockResult(new StockResultEvent(7L, false, "late duplicate"));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        verify(bridge, never()).send(anyString(), any());
    }

    private static CustomerOrder pendingOrder() {
        return new CustomerOrder("ana@example.com", List.of(new OrderLine(1L, "Keyboard", BigDecimal.TEN, 1)));
    }
}
