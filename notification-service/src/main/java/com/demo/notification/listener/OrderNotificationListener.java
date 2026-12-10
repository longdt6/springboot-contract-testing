package com.demo.notification.listener;

import com.demo.notification.event.OrderCreatedEvent;
import com.demo.notification.model.NotificationRecord;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Production Spring Kafka consumer listening to topic "order.created".
 *
 * The handler method accepts the raw JSON payload and deserializes it with ObjectMapper,
 * allowing Pact Message Consumer tests to exercise the exact same listener code without Kafka.
 */
@Component
public class OrderNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(OrderNotificationListener.class);

    private final ObjectMapper objectMapper;

    public OrderNotificationListener(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = "order.created", groupId = "notification-service")
    public NotificationRecord onOrderCreated(String rawPayload) {
        OrderCreatedEvent event = deserialize(rawPayload);

        if (event.customerEmail() == null || event.customerEmail().isBlank()) {
            throw new IllegalArgumentException("customerEmail is required to send order confirmation");
        }

        NotificationRecord notification = new NotificationRecord(
                event.customerEmail(),
                "Order Confirmed: " + event.orderId(),
                String.format("Thank you! Your order %s for %d x %s was created at %s.",
                        event.orderId(), event.quantity(), event.sku(), event.createdAt())
        );

        log.info("Dispatched email notification to={} subject={}",
                notification.recipientEmail(), notification.subject());
        return notification;
    }

    private OrderCreatedEvent deserialize(String rawPayload) {
        try {
            return objectMapper.readValue(rawPayload, OrderCreatedEvent.class);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Failed to deserialize OrderCreatedEvent payload", e);
        }
    }
}
