package com.demo.order.contract;

import au.com.dius.pact.provider.MessageAndMetadata;
import au.com.dius.pact.provider.PactVerifyProvider;
import com.demo.order.event.OrderCreatedEvent;
import com.demo.order.event.OrderEventPublisher;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;

/**
 * Concrete message producer invoked by Pact's MessageTestTarget.
 * Exercises the exact same OrderEventPublisher serialization logic used in production Kafka publishing,
 * without requiring a running Kafka broker.
 */
public class OrderEventPactProducer {

    private final OrderEventPublisher publisher;

    public OrderEventPactProducer() {
        ObjectMapper objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        this.publisher = new OrderEventPublisher(null, objectMapper);
    }

    @PactVerifyProvider("an order created event")
    public MessageAndMetadata verifyOrderCreatedEvent() {
        OrderCreatedEvent event = new OrderCreatedEvent(
                "550e8400-e29b-41d4-a716-446655440000",
                "SKU-100",
                2,
                new BigDecimal("299.98"),
                "buyer@example.com",
                Instant.parse("2026-12-10T08:30:00Z")
        );

        String jsonPayload = publisher.serializeEvent(event);

        return new MessageAndMetadata(
                jsonPayload.getBytes(StandardCharsets.UTF_8),
                Map.of(
                        "contentType", "application/json",
                        "kafka_topic", OrderEventPublisher.ORDER_CREATED_TOPIC
                )
        );
    }
}
