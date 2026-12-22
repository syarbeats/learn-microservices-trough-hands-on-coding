package com.example.shop.product.controller;

import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Shows where configuration comes from. {@code demo.greeting} is read from config-repo,
 * the DB user name from Vault. Change the greeting in config-repo/application.yml,
 * then POST /actuator/refresh to see it change without a restart (thanks to @RefreshScope).
 */
@Tag(name = "Configuration")
@RestController
@RefreshScope
public class ConfigInfoController {

    @Value("${demo.greeting:not set}")
    private String greeting;

    @Value("${spring.datasource.username:not set}")
    private String dbUser;

    @Value("${demo.shared-secret:not set}")
    private String sharedSecret;

    @Operation(summary = "Show values read from config-repo and Vault (secrets are masked)")
    @GetMapping("/products/config-info")
    public Map<String, String> configInfo() {
        return Map.of(
                "greeting (config-repo)", greeting,
                "db user (Vault)", dbUser,
                "shared secret (Vault, masked)", mask(sharedSecret));
    }

    private static String mask(String value) {
        return value.length() <= 4 ? "****" : "****" + value.substring(value.length() - 4);
    }
}
