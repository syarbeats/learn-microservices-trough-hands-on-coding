package com.example.shop.config;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Serves the real config-repo/ files. Vault is left out (native profile only), so this checks
 * that every service's YAML parses and is found under the right name.
 */
@SpringBootTest(properties = {
        "spring.profiles.active=native",
        "spring.cloud.config.server.native.search-locations=file:../config-repo"
})
@AutoConfigureMockMvc
class ConfigServerIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Test
    void servesServiceSpecificAndSharedFiles() throws Exception {
        mvc.perform(get("/order-service/default"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.propertySources[*].name", hasItem("file:../config-repo/order-service.yml")))
                .andExpect(jsonPath("$.propertySources[*].name", hasItem("file:../config-repo/application.yml")))
                .andExpect(jsonPath("$.propertySources[0].source['spring.cloud.stream.bindings.orderPlaced-out-0.destination']")
                        .value("order.placed"));
    }

    @Test
    void servesGatewayRoutes() throws Exception {
        mvc.perform(get("/api-gateway/default"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.propertySources[0].source['spring.cloud.gateway.server.webflux.routes[0].uri']")
                        .value("lb://product-service"));
    }

    @Test
    void healthIsUp() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(jsonPath("$.status").value("UP"));
    }
}
