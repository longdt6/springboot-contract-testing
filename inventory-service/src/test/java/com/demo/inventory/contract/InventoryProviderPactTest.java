package com.demo.inventory.contract;

import au.com.dius.pact.provider.junit5.PactVerificationContext;
import au.com.dius.pact.provider.junit5.PactVerificationInvocationContextProvider;
import au.com.dius.pact.provider.junitsupport.Provider;
import au.com.dius.pact.provider.junitsupport.State;
import au.com.dius.pact.provider.junitsupport.loader.PactBroker;
import au.com.dius.pact.provider.spring.spring6.Spring6MockMvcTestTarget;
import com.demo.inventory.controller.InventoryController;
import com.demo.inventory.exception.GlobalExceptionHandler;
import com.demo.inventory.exception.InventoryNotFoundException;
import com.demo.inventory.model.InventoryItem;
import com.demo.inventory.service.InventoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.TestTemplate;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.mockito.Mockito.when;

/**
 * Spring Boot Web-Slice Provider Verification against Pact Broker.
 *
 * Key architectural highlights:
 * - Pulls all consumer pacts for "inventory-service" from Pact Broker (order-service + angular-web)
 *   and publishes verification results back to Pact Broker UI.
 * - Uses @WebMvcTest + Spring6MockMvcTestTarget: ZERO PostgreSQL/Redis/WireMock/Testcontainers needed,
 *   runs in ~1 second while testing the REAL InventoryController, GlobalExceptionHandler, Jackson DTOs,
 *   and Kong header (X-Consumer-Id).
 */
@Provider("inventory-service")
@PactBroker
@WebMvcTest(controllers = InventoryController.class)
@Import(GlobalExceptionHandler.class)
class InventoryProviderPactTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private InventoryService inventoryService;

    @BeforeEach
    void setUp(PactVerificationContext context) {
        if (context != null) {
            context.setTarget(new Spring6MockMvcTestTarget(mockMvc));
        }
    }

    @TestTemplate
    @ExtendWith(PactVerificationInvocationContextProvider.class)
    void verifyPactInteraction(PactVerificationContext context) {
        context.verifyInteraction();
    }

    @State("product SKU-100 exists in inventory")
    void productSku100Exists() {
        when(inventoryService.getBySku("SKU-100"))
                .thenReturn(new InventoryItem(
                        "SKU-100",
                        "Mechanical Keyboard Pro",
                        42,
                        new BigDecimal("149.99"),
                        "USD"
                ));
    }

    @State("product SKU-404 does not exist")
    void productSku404DoesNotExist() {
        when(inventoryService.getBySku("SKU-404"))
                .thenThrow(new InventoryNotFoundException("SKU-404"));
    }
}
