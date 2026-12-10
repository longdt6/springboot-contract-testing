package com.demo.order.contract;

import au.com.dius.pact.consumer.MockServer;
import au.com.dius.pact.consumer.dsl.PactDslJsonBody;
import au.com.dius.pact.consumer.dsl.PactDslWithProvider;
import au.com.dius.pact.consumer.junit5.PactConsumerTestExt;
import au.com.dius.pact.consumer.junit5.PactTestFor;
import au.com.dius.pact.core.model.PactSpecVersion;
import au.com.dius.pact.core.model.RequestResponsePact;
import au.com.dius.pact.core.model.annotations.Pact;
import com.demo.order.client.InventoryClient;
import com.demo.order.model.InventoryResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * HTTP Consumer Pact Test: order-service -> inventory-service.
 *
 * Runs against Pact's in-memory MockServer (no real inventory-service required)
 * and generates: pacts/order-service-inventory-service.json
 */
@ExtendWith(PactConsumerTestExt.class)
@PactTestFor(providerName = "inventory-service", pactVersion = PactSpecVersion.V3)
class InventoryConsumerPactTest {

    @Pact(consumer = "order-service")
    RequestResponsePact existingInventoryPact(PactDslWithProvider builder) {
        return builder
                .given("product SKU-100 exists in inventory")
                .uponReceiving("a request from order-service for existing product SKU-100")
                .path("/api/inventory/SKU-100")
                .method("GET")
                .willRespondWith()
                .status(200)
                .headers(Map.of("Content-Type", "application/json"))
                .body(new PactDslJsonBody()
                        .stringType("sku", "SKU-100")
                        .integerType("availableQuantity", 42)
                        .decimalType("unitPrice", 149.99)
                )
                .toPact();
    }

    @Pact(consumer = "order-service")
    RequestResponsePact missingInventoryPact(PactDslWithProvider builder) {
        return builder
                .given("product SKU-404 does not exist")
                .uponReceiving("a request from order-service for missing product SKU-404")
                .path("/api/inventory/SKU-404")
                .method("GET")
                .willRespondWith()
                .status(404)
                .headers(Map.of("Content-Type", "application/json"))
                .body(new PactDslJsonBody()
                        .stringType("code", "PRODUCT_NOT_FOUND")
                        .stringType("message", "Inventory item not found for SKU: SKU-404")
                )
                .toPact();
    }

    @Test
    @PactTestFor(pactMethod = "existingInventoryPact")
    void shouldFetchAvailableInventoryFromProvider(MockServer mockServer) {
        InventoryClient client = new InventoryClient(RestClient.builder(), mockServer.getUrl());

        Optional<InventoryResponse> result = client.getInventory("SKU-100");

        assertThat(result).isPresent();
        assertThat(result.get().sku()).isEqualTo("SKU-100");
        assertThat(result.get().availableQuantity()).isEqualTo(42);
        assertThat(result.get().unitPrice()).isEqualByComparingTo(new BigDecimal("149.99"));
    }

    @Test
    @PactTestFor(pactMethod = "missingInventoryPact")
    void shouldReturnEmptyOptionalWhenInventoryIsNotFound(MockServer mockServer) {
        InventoryClient client = new InventoryClient(RestClient.builder(), mockServer.getUrl());

        Optional<InventoryResponse> result = client.getInventory("SKU-404");

        assertThat(result).isEmpty();
    }
}
