package com.demo.inventory.service;

import com.demo.inventory.client.PricingClient;
import com.demo.inventory.client.PricingQuote;
import com.demo.inventory.config.CacheNames;
import com.demo.inventory.entity.InventoryEntity;
import com.demo.inventory.exception.ExternalPricingException;
import com.demo.inventory.exception.InventoryNotFoundException;
import com.demo.inventory.model.InventoryItem;
import com.demo.inventory.repository.InventoryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/**
 * Production InventoryService integrating:
 * 1) PostgreSQL (Spring Data JPA + Flyway) via {@link InventoryRepository}
 * 2) Redis Cache via {@link Cacheable}
 * 3) External Pricing HTTP API via {@link PricingClient}
 */
@Service
public class InventoryService {

    private static final Logger log = LoggerFactory.getLogger(InventoryService.class);

    private final InventoryRepository inventoryRepository;
    private final PricingClient pricingClient;

    public InventoryService(InventoryRepository inventoryRepository, PricingClient pricingClient) {
        this.inventoryRepository = inventoryRepository;
        this.pricingClient = pricingClient;
    }

    @Cacheable(cacheNames = CacheNames.INVENTORY, key = "#sku")
    @Transactional(readOnly = true)
    public InventoryItem getBySku(String sku) {
        InventoryEntity entity = inventoryRepository.findBySku(sku)
                .orElseThrow(() -> new InventoryNotFoundException(sku));

        BigDecimal unitPrice = entity.getBasePrice();
        String currency = entity.getCurrency();

        try {
            PricingQuote liveQuote = pricingClient.fetchLivePrice(sku).orElse(null);
            if (liveQuote != null && liveQuote.unitPrice() != null) {
                unitPrice = liveQuote.unitPrice();
                if (liveQuote.currency() != null && !liveQuote.currency().isBlank()) {
                    currency = liveQuote.currency();
                }
            }
        } catch (ExternalPricingException ex) {
            log.warn("Pricing API unavailable for sku={}, falling back to basePrice: {}", sku, ex.getMessage());
        }

        return new InventoryItem(
                entity.getSku(),
                entity.getDisplayName(),
                entity.getAvailableQuantity(),
                unitPrice,
                currency
        );
    }
}
