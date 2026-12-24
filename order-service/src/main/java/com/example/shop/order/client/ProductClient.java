package com.example.shop.order.client;

import java.math.BigDecimal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Synchronous call to product-service. Note the URL: {@code http://product-service} is a
 * <em>service name</em>, not a host. The {@code @LoadBalanced} RestClient asks Eureka for the
 * live instances and Spring Cloud LoadBalancer picks one (round-robin by default).
 */
@Component
public class ProductClient {

    private static final Logger log = LoggerFactory.getLogger(ProductClient.class);
    private final RestClient restClient;

    public ProductClient(RestClient.Builder loadBalancedBuilder) {
        this.restClient = loadBalancedBuilder.baseUrl("http://product-service").build();
    }

    public ProductDto getProduct(Long id) {
        try {
            ResponseEntity<ProductDto> response = restClient.get()
                    .uri("/products/{id}", id)
                    .retrieve()
                    .toEntity(ProductDto.class);
            log.info("Product {} served by {}", id, response.getHeaders().getFirst("X-Served-By"));
            return response.getBody();
        } catch (HttpClientErrorException.NotFound e) {
            log.warn("Product {} does not exist", id);
            throw new UnknownProductException(id);
        }
    }

    public record ProductDto(Long id, String sku, String name, BigDecimal price) {
    }

    public static class UnknownProductException extends RuntimeException {
        public UnknownProductException(Long id) {
            super("Unknown product " + id);
        }
    }
}
