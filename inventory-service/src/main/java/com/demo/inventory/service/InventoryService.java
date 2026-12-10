package com.demo.inventory.service;

import com.demo.inventory.model.InventoryItem;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

@Service
public class InventoryService {

    private static final Map<String, InventoryItem> CATALOG = Map.of(
            "SKU-100", new InventoryItem("SKU-100", "Mechanical Keyboard Pro", 42, new BigDecimal("149.99"), "USD"),
            "SKU-200", new InventoryItem("SKU-200", "Ergonomic Wireless Mouse", 18, new BigDecimal("79.50"), "USD")
    );

    public Optional<InventoryItem> findBySku(String sku) {
        return Optional.ofNullable(CATALOG.get(sku));
    }
}
