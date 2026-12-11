package com.demo.inventory.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PricingQuote(
        String sku,
        BigDecimal unitPrice,
        String currency
) {
}
