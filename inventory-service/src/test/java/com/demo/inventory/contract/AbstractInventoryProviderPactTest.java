package com.demo.inventory.contract;

import au.com.dius.pact.provider.junit5.PactVerificationContext;
import au.com.dius.pact.provider.junit5.PactVerificationInvocationContextProvider;
import au.com.dius.pact.provider.junitsupport.Provider;
import au.com.dius.pact.provider.junitsupport.State;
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
 * Lightweight Spring Boot Web-Slice Provider verification for inventory-service.
 *
 * Key architectural point (compare with Component Testing):
 * - Even though inventory-service connects to PostgreSQL (JPA + Flyway), Redis Cache,
 *   and an External Pricing HTTP API in production, this Contract Test uses @WebMvcTest
 *   + Spring6MockMvcTestTarget!
 * - Result: ZERO Testcontainers, ZERO PostgreSQL/Redis/WireMock needed, runs in ~1 second
 *   while exercising the REAL InventoryController, GlobalExceptionHandler, Jackson DTOs,
 *   and Kong header (X-Consumer-Id) for BOTH:
 *     1) order-service (Java / Spring Boot: 200 OK & 404 Not Found)
 *     2) angular-web   (TypeScript / Angular via Kong Gateway)
 */
@Provider("inventory-service")
@WebMvcTest(controllers = InventoryController.class)
@Import(GlobalExceptionHandler.class)
public abstract class AbstractInventoryProviderPactTest {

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
