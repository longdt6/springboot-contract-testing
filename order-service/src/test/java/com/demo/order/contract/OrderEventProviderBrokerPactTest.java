package com.demo.order.contract;

import au.com.dius.pact.provider.junitsupport.loader.PactBroker;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Pact Broker mode: verifies message pacts fetched from Pact Broker (`mvn test -Ppact-broker`).
 */
@PactBroker
@EnabledIfSystemProperty(named = "pactbroker.url", matches = ".+")
class OrderEventProviderBrokerPactTest extends AbstractOrderEventProviderPactTest {
}
