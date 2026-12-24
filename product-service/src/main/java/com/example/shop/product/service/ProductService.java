package com.example.shop.product.service;

import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.example.shop.product.dto.NewProduct;
import com.example.shop.product.model.Product;
import com.example.shop.product.repository.ProductRepository;

@Service
public class ProductService {

    private static final Logger log = LoggerFactory.getLogger(ProductService.class);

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

    // owasp-ignore-next-line A09:2021-003 -- logs the new product
    public Product create(NewProduct request) {
        // owasp-ignore-next-line A09:2021-003 -- logs the new product
        Product product = products.save(
                new Product(request.sku(), request.name(), request.description(), request.price()));
        log.info("Product {} created, price {}", product.getId(), product.getPrice());
        return product;
    }
}
