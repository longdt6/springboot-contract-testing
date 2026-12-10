package com.demo.order.client;

import com.demo.order.model.InventoryResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.Optional;

@Component
public class InventoryClient {

    private final RestClient restClient;

    public InventoryClient(
            RestClient.Builder restClientBuilder,
            @Value("${clients.inventory.base-url:http://localhost:8081}") String baseUrl
    ) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
    }

    public Optional<InventoryResponse> getInventory(String sku) {
        try {
            InventoryResponse response = restClient.get()
                    .uri("/api/inventory/{sku}", sku)
                    .retrieve()
                    .body(InventoryResponse.class);
            return Optional.ofNullable(response);
        } catch (HttpClientErrorException ex) {
            if (ex.getStatusCode() == HttpStatus.NOT_FOUND) {
                return Optional.empty();
            }
            throw ex;
        }
    }
}
