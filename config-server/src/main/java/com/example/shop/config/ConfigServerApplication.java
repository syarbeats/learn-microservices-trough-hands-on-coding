package com.example.shop.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.config.server.EnableConfigServer;

/**
 * Central configuration for every service.
 * <p>
 * Runs a <b>composite</b> backend: plain settings come from the files in {@code config-repo/},
 * secrets (DB passwords, broker credentials, API keys) come from HashiCorp Vault.
 * Clients must send a Vault token ({@code spring.cloud.config.token}) to read their secrets.
 */
@SpringBootApplication
@EnableConfigServer
public class ConfigServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(ConfigServerApplication.class, args);
    }
}
