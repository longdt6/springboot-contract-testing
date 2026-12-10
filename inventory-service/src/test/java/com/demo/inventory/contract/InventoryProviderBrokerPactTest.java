package com.demo.inventory.contract;

import au.com.dius.pact.provider.junitsupport.loader.PactBroker;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Pact Broker mode: loads consumer pacts from Pact Broker and publishes verification results back.
 * Activated via `mvn test -Ppact-broker` (requires `docker compose up -d`).
 */
@PactBroker
@EnabledIfSystemProperty(named = "pactbroker.url", matches = ".+")
class InventoryProviderBrokerPactTest extends AbstractInventoryProviderPactTest {
}
