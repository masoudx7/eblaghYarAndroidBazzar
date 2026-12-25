import { registerPlugin } from '@capacitor/core';
import type { StoreBillingAdapter, StorePurchaseItem } from './storePlugin.types';

export const MYKET_RSA_PUBLIC_KEY =
  'MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQCiOrLsHwp5r6CeIm/ydDXlCsjlSzMGe+u1tAFuw0lstCgyJy6kJX/zl/Po0vJKpmbsQSc+ua3fE8MmrDpPeBTxUNEbjNjdCQWWCc6SZrMHZvPSz82Fxyhyf/A8GkAPtv9CtVsELNLKr1mcOueD3SJtl5S4eYiNvT6NgXjicAfkswIDAQAB';

interface MyketNativePlugin {
  initialize(options: { rsaPublicKey: string }): Promise<{ connected?: boolean; state?: string }>;
  getConnectionState(): Promise<{ state?: string }>;
  getPurchaseInfo(): Promise<{ purchases?: StorePurchaseItem[] }>;
  purchaseProduct(options: { productId: string; payload?: string }): Promise<{
    state?: string;
    purchase?: StorePurchaseItem;
  }>;
  consumeProduct(options: { token: string }): Promise<{ consumed?: boolean }>;
}

const MyketBilling = registerPlugin<MyketNativePlugin>('MyketBilling');

export const storeBilling: StoreBillingAdapter = {
  storeId: 'myket',
  storeDisplayName: 'مایکت',
  rsaPublicKey: MYKET_RSA_PUBLIC_KEY,
  initialize: () => MyketBilling.initialize({ rsaPublicKey: MYKET_RSA_PUBLIC_KEY }),
  getConnectionState: () => MyketBilling.getConnectionState(),
  getPurchaseInfo: () => MyketBilling.getPurchaseInfo(),
  purchaseProduct: (options) => MyketBilling.purchaseProduct(options),
  consumeProduct: (options) => MyketBilling.consumeProduct(options),
};
