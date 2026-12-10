package com.demo.inventory.controller;

import com.demo.inventory.model.ErrorResponse;
import com.demo.inventory.service.InventoryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/inventory")
public class InventoryController {

    private static final Logger log = LoggerFactory.getLogger(InventoryController.class);

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    /**
     * Exposes inventory details for both internal microservices (e.g. order-service)
     * and external clients routed through Kong API Gateway (which injects X-Consumer-Id).
     */
    @GetMapping("/{sku}")
    public ResponseEntity<?> getInventory(
            @PathVariable String sku,
            @RequestHeader(value = "X-Consumer-Id", required = false) String kongConsumerId
    ) {
        if (kongConsumerId != null && !kongConsumerId.isBlank()) {
            log.info("Inventory lookup for sku={} routed via Kong consumer={}", sku, kongConsumerId);
        }

        return inventoryService.findBySku(sku)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(new ErrorResponse("PRODUCT_NOT_FOUND", "Inventory item not found for SKU: " + sku)));
    }
}
