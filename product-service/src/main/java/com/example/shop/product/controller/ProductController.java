package com.example.shop.product.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.shop.product.dto.NewProduct;
import com.example.shop.product.model.Product;
import com.example.shop.product.service.ProductService;

@Tag(name = "Products")
@RestController
@RequestMapping("/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @Operation(summary = "List all products")
    @GetMapping
    public List<Product> all() {
        return productService.findAll();
    }

    @Operation(summary = "Get a product by id")
    @ApiResponse(responseCode = "200", description = "The product", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "No product with this id", content = @Content)
    @GetMapping("/{id}")
    public ResponseEntity<Product> one(@PathVariable Long id) {
        return ResponseEntity.of(productService.findById(id));
    }

    @Operation(summary = "Add a product to the catalog")
    @ApiResponse(responseCode = "201", description = "The new product", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Missing SKU or name, or a price below 0.01", content = @Content)
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    // owasp-ignore-next-line A09:2021-003 -- AdminAccessConfig lets only admins in and logs the change
    public Product create(@Valid @RequestBody NewProduct request) {
        // owasp-ignore-next-line A01:2021-004, A09:2021-003 -- AdminAccessConfig lets only admins in and logs the change
        return productService.create(request);
    }
}
