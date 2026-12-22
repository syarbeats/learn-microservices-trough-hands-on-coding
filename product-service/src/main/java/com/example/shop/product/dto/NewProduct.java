package com.example.shop.product.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record NewProduct(@NotBlank String sku,
                         @NotBlank String name,
                         String description,
                         @NotNull @DecimalMin("0.01") BigDecimal price) {
}
