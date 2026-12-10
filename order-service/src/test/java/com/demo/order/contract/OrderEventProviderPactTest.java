package com.demo.order.contract;

import au.com.dius.pact.provider.junitsupport.loader.PactFolder;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;

/**
 * Default local mode: verifies message pacts stored in ../pacts/.
 */
@PactFolder("../pacts")
@DisabledIfSystemProperty(named = "pactbroker.url", matches = ".+")
class OrderEventProviderPactTest extends AbstractOrderEventProviderPactTest {
}
