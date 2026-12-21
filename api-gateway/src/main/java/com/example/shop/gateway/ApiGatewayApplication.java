package com.example.shop.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Single entry point (port 8080). Routes are defined in {@code config-repo/api-gateway.yml};
 * {@code lb://service-name} URIs are resolved through Eureka and balanced by Spring Cloud LoadBalancer.
 */
@SpringBootApplication
public class ApiGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(ApiGatewayApplication.class, args);
    }
}
