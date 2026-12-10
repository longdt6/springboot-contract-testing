package com.demo.inventory.contract;

import au.com.dius.pact.provider.junitsupport.loader.PactFolder;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;

/**
 * Default local mode: loads all consumer pact files from ../pacts/ folder.
 * Runs automatically with `mvn test` (no Docker / Pact Broker required).
 */
@PactFolder("../pacts")
@DisabledIfSystemProperty(named = "pactbroker.url", matches = ".+")
class InventoryProviderPactTest extends AbstractInventoryProviderPactTest {
}
