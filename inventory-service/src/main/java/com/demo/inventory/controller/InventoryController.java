package com.demo.inventory.controller;

import com.demo.inventory.model.InventoryItem;
import com.demo.inventory.service.InventoryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
     * 404 Not Found is mapped centrally by {@link com.demo.inventory.exception.GlobalExceptionHandler}.
     */
    @GetMapping("/{sku}")
    public InventoryItem getInventory(
            @PathVariable String sku,
            @RequestHeader(value = "X-Consumer-Id", required = false) String kongConsumerId
    ) {
        if (kongConsumerId != null && !kongConsumerId.isBlank()) {
            log.info("Inventory lookup for sku={} routed via Kong consumer={}", sku, kongConsumerId);
        }

        return inventoryService.getBySku(sku);
    }
}
