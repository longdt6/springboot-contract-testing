package com.demo.inventory.model;

import java.math.BigDecimal;

/**
 * Inventory response DTO shared across multiple consumers:
 * - order-service (Spring Boot): consumes sku, availableQuantity, unitPrice
 * - angular-web (TypeScript/Kong): consumes sku, displayName, unitPrice, currency
 *
 * Notice how different consumers depend on overlapping but distinct subsets of fields!
 */
public record InventoryItem(
        String sku,
        String displayName,
        int availableQuantity,
        BigDecimal unitPrice,
        String currency
) {
}
