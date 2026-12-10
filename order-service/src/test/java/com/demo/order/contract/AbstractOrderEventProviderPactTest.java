package com.demo.order.contract;

import au.com.dius.pact.provider.junit5.MessageTestTarget;
import au.com.dius.pact.provider.junit5.PactVerificationContext;
import au.com.dius.pact.provider.junit5.PactVerificationInvocationContextProvider;
import au.com.dius.pact.provider.junitsupport.Provider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.TestTemplate;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

/**
 * Asynchronous Messaging Provider Pact Test: order-service -> notification-service.
 *
 * Notice how fast and isolated this is:
 * - No Kafka broker, Zookeeper, or Testcontainers needed!
 * - Delegates message generation to {@link OrderEventPactProducer}, which invokes
 *   the production OrderEventPublisher JSON serialization logic.
 */
@Provider("order-service")
public abstract class AbstractOrderEventProviderPactTest {

    @BeforeEach
    void setUp(PactVerificationContext context) {
        if (context != null) {
            context.setTarget(new MessageTestTarget(List.of("com.demo.order.contract")));
        }
    }

    @TestTemplate
    @ExtendWith(PactVerificationInvocationContextProvider.class)
    void verifyMessagePact(PactVerificationContext context) {
        context.verifyInteraction();
    }
}
