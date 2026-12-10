package com.demo.notification.contract;

import au.com.dius.pact.consumer.MessagePactBuilder;
import au.com.dius.pact.consumer.dsl.PactDslJsonBody;
import au.com.dius.pact.consumer.junit5.PactConsumerTestExt;
import au.com.dius.pact.consumer.junit5.PactTestFor;
import au.com.dius.pact.consumer.junit5.ProviderType;
import au.com.dius.pact.core.model.PactSpecVersion;
import au.com.dius.pact.core.model.annotations.Pact;
import au.com.dius.pact.core.model.messaging.Message;
import au.com.dius.pact.core.model.messaging.MessagePact;
import com.demo.notification.listener.OrderNotificationListener;
import com.demo.notification.model.NotificationRecord;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Asynchronous Message Consumer Pact Test: notification-service <- order-service (Kafka).
 *
 * Defines the contract for OrderCreatedEvent using Pact Matchers (no hardcoded brittle values),
 * runs OrderNotificationListener directly without Kafka, and generates:
 *   pacts/notification-service-order-service.json
 */
@ExtendWith(PactConsumerTestExt.class)
@PactTestFor(providerName = "order-service", providerType = ProviderType.ASYNCH, pactVersion = PactSpecVersion.V3)
class OrderEventConsumerPactTest {

    @Pact(consumer = "notification-service")
    MessagePact orderCreatedEventPact(MessagePactBuilder builder) {
        PactDslJsonBody body = new PactDslJsonBody()
                .uuid("orderId", "550e8400-e29b-41d4-a716-446655440000")
                .stringType("sku", "SKU-100")
                .integerType("quantity", 2)
                .stringMatcher("customerEmail", "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$", "buyer@example.com")
                .stringMatcher("createdAt", "^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d+)?Z$", "2026-12-10T08:30:00Z");

        return builder
                .expectsToReceive("an order created event")
                .withMetadata(Map.of(
                        "contentType", "application/json",
                        "kafka_topic", "order.created"
                ))
                .withContent(body)
                .toPact();
    }

    @Test
    @PactTestFor(pactMethod = "orderCreatedEventPact")
    void shouldHandleOrderCreatedEventAndBuildEmailNotification(List<Message> messages) {
        assertThat(messages).hasSize(1);

        ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        OrderNotificationListener listener = new OrderNotificationListener(objectMapper);

        NotificationRecord record = listener.onOrderCreated(messages.getFirst().contentsAsString());

        assertThat(record.recipientEmail()).isEqualTo("buyer@example.com");
        assertThat(record.subject()).contains("550e8400-e29b-41d4-a716-446655440000");
        assertThat(record.body()).contains("2 x SKU-100");
    }
}
