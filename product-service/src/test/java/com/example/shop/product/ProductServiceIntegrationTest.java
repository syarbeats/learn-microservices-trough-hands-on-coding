package com.example.shop.product;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Full application against a real Postgres started by Testcontainers (needs Docker). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class ProductServiceIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Autowired
    MockMvc mvc;

    @Test
    void seedsTheCatalogFromDataSql() throws Exception {
        mvc.perform(get("/products/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("KB-001"))
                .andExpect(jsonPath("$.price").value(89.90));
        mvc.perform(get("/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(greaterThan(3)));
    }

    @Test
    void unknownProductIs404() throws Exception {
        mvc.perform(get("/products/9999")).andExpect(status().isNotFound());
    }

    @Test
    void createsAProductAfterTheSeededIds() throws Exception {
        mvc.perform(post("/products").header("X-User-Role", "ADMIN").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sku":"TST-1","name":"Test item","price":9.99}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(greaterThan(4)));
    }

    @Test
    void onlyAdminsAddProducts() throws Exception {
        String product = """
                {"sku":"TST-2","name":"Test item","price":9.99}""";
        mvc.perform(post("/products").contentType(MediaType.APPLICATION_JSON).content(product))
                .andExpect(status().isForbidden());
        mvc.perform(post("/products").header("X-User-Role", "CUSTOMER")
                        .contentType(MediaType.APPLICATION_JSON).content(product))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectsInvalidProducts() throws Exception {
        mvc.perform(post("/products").header("X-User-Role", "ADMIN").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sku":"","name":"No sku","price":0}"""))
                .andExpect(status().isBadRequest());
    }

    @Test
    void tagsEveryResponseWithTheServingInstance() throws Exception {
        mvc.perform(get("/products"))
                .andExpect(header().string("X-Served-By", startsWith("product-service@")));
    }

    @Test
    void exposesConfigAndMaskedSecret() throws Exception {
        mvc.perform(get("/products/config-info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$['greeting (config-repo)']").value("Hello from config-repo/application.yml"))
                .andExpect(jsonPath("$['shared secret (Vault, masked)']").value("****1234"));
    }

    @Test
    void servesApiDocsAndSwaggerUi() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Product Service"))
                .andExpect(jsonPath("$.servers[0].url").value("http://localhost"))
                .andExpect(jsonPath("$.paths['/products/{id}'].get.summary").exists());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }

    @Test
    void apiDocsUseTheGatewayPrefixWhenForwarded() throws Exception {
        mvc.perform(get("/v3/api-docs").header("X-Api-Prefix", "/api"))
                .andExpect(jsonPath("$.servers[0].url").value("/api"));
    }
}
