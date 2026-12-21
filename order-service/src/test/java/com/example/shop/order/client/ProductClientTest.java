package com.example.shop.order.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * Checks the HTTP contract with product-service using a mocked server. The load balancer itself
 * is not involved here: the URL host is the logical service name.
 */
class ProductClientTest {

    MockRestServiceServer server;
    ProductClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new ProductClient(builder);
    }

    @Test
    void readsTheProduct() {
        server.expect(requestTo("http://product-service/products/1"))
                .andRespond(withSuccess("""
                        {"id":1,"sku":"KB-001","name":"Keyboard","price":89.90}""", MediaType.APPLICATION_JSON));

        ProductClient.ProductDto product = client.getProduct(1L);

        assertThat(product.name()).isEqualTo("Keyboard");
        assertThat(product.price()).isEqualByComparingTo("89.90");
        server.verify();
    }

    @Test
    void translates404IntoUnknownProduct() {
        server.expect(requestTo("http://product-service/products/99")).andRespond(withResourceNotFound());

        assertThatThrownBy(() -> client.getProduct(99L))
                .isInstanceOf(ProductClient.UnknownProductException.class)
                .hasMessageContaining("99");
    }
}
