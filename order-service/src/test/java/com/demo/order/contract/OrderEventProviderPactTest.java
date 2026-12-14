package com.demo.order.contract;

import au.com.dius.pact.provider.junit5.MessageTestTarget;
import au.com.dius.pact.provider.junit5.PactVerificationContext;
import au.com.dius.pact.provider.junit5.PactVerificationInvocationContextProvider;
import au.com.dius.pact.provider.junitsupport.Provider;
import au.com.dius.pact.provider.junitsupport.loader.PactBroker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.TestTemplate;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

/**
 * Asynchronous Messaging Provider Pact Test against Pact Broker: order-service -> notification-service.
 *
 * Pulls message contracts from Pact Broker, invokes {@link OrderEventPactProducer} (using the
 * production OrderEventPublisher JSON serialization without requiring Kafka), and publishes
 * verification results back to Pact Broker UI.
 */
@Provider("order-service")
@PactBroker
class OrderEventProviderPactTest {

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
