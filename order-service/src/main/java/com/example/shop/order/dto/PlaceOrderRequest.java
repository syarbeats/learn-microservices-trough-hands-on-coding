package com.example.shop.order.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

public record PlaceOrderRequest(@NotEmpty List<@Valid Item> items) {

    public record Item(@NotNull @Schema(example = "1") Long productId,
                       @Min(1) @Schema(example = "2") int quantity) {
    }
}
