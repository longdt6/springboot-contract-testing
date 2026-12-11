package com.demo.inventory.client;

import com.demo.inventory.exception.ExternalPricingException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Optional;

/**
 * Outbound HTTP client calling an external Pricing API via Spring RestClient.
 * In production, enriches inventory catalog items with live pricing/currency.
 */
@Component
public class PricingClient {

    private final RestClient pricingRestClient;

    public PricingClient(RestClient pricingRestClient) {
        this.pricingRestClient = pricingRestClient;
    }

    public Optional<PricingQuote> fetchLivePrice(String sku) {
        try {
            PricingQuote quote = pricingRestClient.get()
                    .uri("/api/pricing/{sku}", sku)
                    .retrieve()
                    .body(PricingQuote.class);
            return Optional.ofNullable(quote);
        } catch (RestClientException ex) {
            throw new ExternalPricingException("Failed to fetch live price for SKU: " + sku, ex);
        }
    }
}
