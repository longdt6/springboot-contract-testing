package com.demo.order.event;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Domain event published to Kafka topic "order.created".
 * Consumed asynchronously by notification-service (and potentially other downstream consumers).
 */
public record OrderCreatedEvent(
        String orderId,
        String sku,
        int quantity,
        BigDecimal totalAmount,
        String customerEmail,
        Instant createdAt
) {
}
