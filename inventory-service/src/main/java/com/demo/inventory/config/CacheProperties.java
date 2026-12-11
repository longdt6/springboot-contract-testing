package com.demo.inventory.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.cache")
public record CacheProperties(
        Duration inventoryTtl
) {
    public CacheProperties {
        if (inventoryTtl == null) {
            inventoryTtl = Duration.ofMinutes(5);
        }
    }
}
