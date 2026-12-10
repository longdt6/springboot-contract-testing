package com.demo.order.event;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Production Spring Kafka producer for OrderCreatedEvent.
 *
 * Keeping payload serialization in {@link #serializeEvent(OrderCreatedEvent)} lets Pact Message
 * Provider tests verify the exact wire JSON format without needing a running Kafka broker.
 */
@Component
public class OrderEventPublisher {

    public static final String ORDER_CREATED_TOPIC = "order.created";

    private static final Logger log = LoggerFactory.getLogger(OrderEventPublisher.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public OrderEventPublisher(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    public String serializeEvent(OrderCreatedEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize OrderCreatedEvent", e);
        }
    }

    public void publishOrderCreated(OrderCreatedEvent event) {
        String payload = serializeEvent(event);
        log.info("Publishing OrderCreatedEvent to topic={} key={}", ORDER_CREATED_TOPIC, event.orderId());
        kafkaTemplate.send(ORDER_CREATED_TOPIC, event.orderId(), payload);
    }
}
