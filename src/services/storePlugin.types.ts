export interface StorePurchaseItem {
  productId?: string;
  purchaseToken?: string;
  orderId?: string;
  payload?: string;
}

export interface StoreBillingAdapter {
  storeId: 'bazaar' | 'myket';
  storeDisplayName: string;
  rsaPublicKey: string;
  initialize(): Promise<{ connected?: boolean; state?: string }>;
  getConnectionState(): Promise<{ state?: string }>;
  getPurchaseInfo(): Promise<{ purchases?: StorePurchaseItem[] }>;
  purchaseProduct(options: { productId: string; payload?: string }): Promise<{
    state?: string;
    purchase?: StorePurchaseItem;
  }>;
  consumeProduct(options: { token: string }): Promise<any>;
}
