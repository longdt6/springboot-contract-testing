package com.demo.inventory.contract;

import au.com.dius.pact.provider.junit5.HttpTestTarget;
import au.com.dius.pact.provider.junit5.PactVerificationContext;
import au.com.dius.pact.provider.junit5.PactVerificationInvocationContextProvider;
import au.com.dius.pact.provider.junitsupport.Provider;
import au.com.dius.pact.provider.junitsupport.State;
import com.demo.inventory.model.InventoryItem;
import com.demo.inventory.service.InventoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.TestTemplate;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.Optional;

import static org.mockito.Mockito.when;

/**
 * Shared Spring Boot Provider verification setup for inventory-service.
 *
 * Notice:
 * - Uses @MockitoBean to isolate provider state without needing a real database.
 * - Automatically verifies ALL consumers of "inventory-service":
 *   1) order-service (Java / Spring Boot)
 *   2) angular-web   (TypeScript / Angular via Kong header X-Consumer-Id)
 */
@Provider("inventory-service")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class AbstractInventoryProviderPactTest {

    @LocalServerPort
    private int port;

    @MockitoBean
    private InventoryService inventoryService;

    @BeforeEach
    void setUp(PactVerificationContext context) {
        if (context != null) {
            context.setTarget(new HttpTestTarget("localhost", port));
        }
    }

    @TestTemplate
    @ExtendWith(PactVerificationInvocationContextProvider.class)
    void verifyPactInteraction(PactVerificationContext context) {
        context.verifyInteraction();
    }

    @State("product SKU-100 exists in inventory")
    void productSku100Exists() {
        when(inventoryService.findBySku("SKU-100"))
                .thenReturn(Optional.of(new InventoryItem(
                        "SKU-100",
                        "Mechanical Keyboard Pro",
                        42,
                        new BigDecimal("149.99"),
                        "USD"
                )));
    }

    @State("product SKU-404 does not exist")
    void productSku404DoesNotExist() {
        when(inventoryService.findBySku("SKU-404"))
                .thenReturn(Optional.empty());
    }
}
