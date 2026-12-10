import path from 'path';
import { MatchersV3, PactV3 } from '@pact-foundation/pact';
import { InventoryApiService } from './inventory.service';

/**
 * Polyglot Consumer Pact Test (TypeScript / Angular -> Spring Boot inventory-service).
 *
 * Running `npm test` generates:
 *   ../pacts/angular-web-inventory-service.json
 * which Spring Boot `inventory-service` automatically verifies during `mvn test`!
 */
describe('Angular Web Consumer Pact -> inventory-service', () => {
  const provider = new PactV3({
    consumer: 'angular-web',
    provider: 'inventory-service',
    dir: path.resolve(__dirname, '../../pacts'),
    logLevel: 'warn',
  });

  it('fetches product card details including displayName and currency via Kong header', async () => {
    provider
      .given('product SKU-100 exists in inventory')
      .uponReceiving('a product card request from angular-web via Kong Gateway')
      .withRequest({
        method: 'GET',
        path: '/api/inventory/SKU-100',
        headers: {
          Accept: 'application/json',
          'X-Consumer-Id': 'angular-web',
        },
      })
      .willRespondWith({
        status: 200,
        headers: {
          'Content-Type': 'application/json',
        },
        body: {
          sku: MatchersV3.string('SKU-100'),
          displayName: MatchersV3.string('Mechanical Keyboard Pro'),
          unitPrice: MatchersV3.decimal(149.99),
          currency: MatchersV3.string('USD'),
        },
      });

    await provider.executeTest(async (mockServer) => {
      const apiService = new InventoryApiService(mockServer.url, 'angular-web');
      const card = await apiService.getProductCard('SKU-100');

      expect(card.sku).toBe('SKU-100');
      expect(card.displayName).toBe('Mechanical Keyboard Pro');
      expect(card.unitPrice).toBeCloseTo(149.99);
      expect(card.currency).toBe('USD');
    });
  });
});
