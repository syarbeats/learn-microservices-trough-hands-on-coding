package com.example.shop.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.example.shop.inventory.events.OrderPlacedEvent;
import com.example.shop.inventory.events.OrderPlacedEvent.Line;
import com.example.shop.inventory.events.StockResultEvent;
import com.example.shop.inventory.model.StockItem;
import com.example.shop.inventory.repository.StockItemRepository;

/** Plain unit test: no Spring, no database. */
@ExtendWith(MockitoExtension.class)
class StockServiceTest {

    @Mock
    StockItemRepository repository;

    StockService service;
    StockItem keyboard;
    StockItem headset;

    @BeforeEach
    void setUp() {
        service = new StockService(repository);
        keyboard = new StockItem(1L, 10);
        headset = new StockItem(4L, 2);
    }

    @Test
    void reservesEveryLineWhenThereIsEnoughStock() {
        when(repository.findById(1L)).thenReturn(Optional.of(keyboard));
        when(repository.findById(4L)).thenReturn(Optional.of(headset));

        StockResultEvent result = service.reserve(order(new Line(1L, 3), new Line(4L, 2)));

        assertThat(result.reserved()).isTrue();
        assertThat(result.orderId()).isEqualTo(42L);
        assertThat(keyboard.getQuantity()).isEqualTo(7);
        assertThat(headset.getQuantity()).isZero();
    }

    @Test
    void reservesNothingWhenOneLineIsShort() {
        when(repository.findById(1L)).thenReturn(Optional.of(keyboard));
        when(repository.findById(4L)).thenReturn(Optional.of(headset));

        StockResultEvent result = service.reserve(order(new Line(1L, 3), new Line(4L, 5)));

        assertThat(result.reserved()).isFalse();
        assertThat(result.reason()).contains("product 4");
        assertThat(keyboard.getQuantity()).isEqualTo(10); // all-or-nothing
        assertThat(headset.getQuantity()).isEqualTo(2);
    }

    @Test
    void rejectsUnknownProducts() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        StockResultEvent result = service.reserve(order(new Line(99L, 1)));

        assertThat(result.reserved()).isFalse();
    }

    private static OrderPlacedEvent order(Line... lines) {
        return new OrderPlacedEvent(42L, "ana@example.com", List.of(lines));
    }
}
