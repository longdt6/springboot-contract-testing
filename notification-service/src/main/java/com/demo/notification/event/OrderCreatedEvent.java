package com.demo.notification.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;

/**
 * Consumer-side view of OrderCreatedEvent from Kafka topic "order.created".
 * Uses Tolerant Reader pattern: ignores fields notification-service doesn't need (e.g. totalAmount).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OrderCreatedEvent(
        String orderId,
        String sku,
        int quantity,
        String customerEmail,
        Instant createdAt
) {
}
