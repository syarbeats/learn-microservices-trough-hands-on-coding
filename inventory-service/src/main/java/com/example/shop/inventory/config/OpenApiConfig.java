package com.example.shop.inventory.config;

import org.springdoc.core.customizers.ServerBaseUrlCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;

/** API docs: the UI is at /swagger-ui.html, the OpenAPI document at /v3/api-docs. */
@Configuration
@OpenAPIDefinition(info = @Info(title = "Inventory Service", version = "1.0.0",
        description = "Stock levels. Stock is reserved over the message broker when an order is placed."))
public class OpenApiConfig {

    /**
     * The gateway sends its path prefix in {@code X-Api-Prefix} when it fetches the document.
     * Using it as a relative server URL makes "Try it out" in the gateway's UI call the gateway.
     */
    @Bean
    ServerBaseUrlCustomizer gatewayPrefixCustomizer() {
        return (serverBaseUrl, request) -> {
            String prefix = request.getHeaders().getFirst("X-Api-Prefix");
            return prefix == null ? serverBaseUrl : prefix;
        };
    }
}
