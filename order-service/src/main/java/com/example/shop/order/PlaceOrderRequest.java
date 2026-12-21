package com.example.shop.order;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

public record PlaceOrderRequest(@NotNull @Email String customerEmail,
                                @NotEmpty List<@Valid Item> items) {

    public record Item(@NotNull Long productId, @Min(1) int quantity) {
    }
}
