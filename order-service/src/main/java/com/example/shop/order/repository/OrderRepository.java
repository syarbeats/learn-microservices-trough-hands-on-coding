package com.example.shop.order.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.shop.order.model.CustomerOrder;

public interface OrderRepository extends JpaRepository<CustomerOrder, Long> {
}
