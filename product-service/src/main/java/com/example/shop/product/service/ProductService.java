package com.example.shop.product.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.example.shop.product.dto.NewProduct;
import com.example.shop.product.model.Product;
import com.example.shop.product.repository.ProductRepository;

@Service
public class ProductService {

    private final ProductRepository products;

    public ProductService(ProductRepository products) {
        this.products = products;
    }

    public List<Product> findAll() {
        return products.findAll();
    }

    public Optional<Product> findById(Long id) {
        return products.findById(id);
    }

    public Product create(NewProduct request) {
        return products.save(new Product(request.sku(), request.name(), request.description(), request.price()));
    }
}
