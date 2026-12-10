package com.demo.order.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;

/**
 * Consumer-side view of inventory-service response.
 * Uses Tolerant Reader pattern: ignores fields order-service does not need
 * (such as displayName and currency, which are used by angular-web/mobile).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record InventoryResponse(
        String sku,
        int availableQuantity,
        BigDecimal unitPrice
) {
}
