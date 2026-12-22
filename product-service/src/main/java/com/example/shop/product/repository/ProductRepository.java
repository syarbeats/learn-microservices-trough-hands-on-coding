package com.example.shop.product.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.shop.product.model.Product;

public interface ProductRepository extends JpaRepository<Product, Long> {
}
