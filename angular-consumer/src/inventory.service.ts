/**
 * Frontend Product Card model consumed by Angular Web (or Mobile App).
 * Notice: depends on `displayName` and `currency`, which Java `order-service` does NOT use.
 */
export interface ProductInventoryCard {
  sku: string;
  displayName: string;
  unitPrice: number;
  currency: string;
}

/**
 * Mirrors an Angular Injectable API service calling inventory-service behind Kong API Gateway.
 * Kong Gateway injects/validates the `X-Consumer-Id` header for external clients.
 */
export class InventoryApiService {
  constructor(
    private readonly baseUrl: string,
    private readonly consumerId: string = 'angular-web'
  ) {}

  async getProductCard(sku: string): Promise<ProductInventoryCard> {
    const response = await fetch(`${this.baseUrl}/api/inventory/${sku}`, {
      method: 'GET',
      headers: {
        Accept: 'application/json',
        'X-Consumer-Id': this.consumerId,
      },
    });

    if (!response.ok) {
      throw new Error(`Failed to load product ${sku}: HTTP ${response.status}`);
    }

    return (await response.json()) as ProductInventoryCard;
  }
}
