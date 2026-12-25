import { CafebazaarPoolakey } from '@salarizadi/capacitor-cafebazaar-poolakey';
import type { StoreBillingAdapter } from './storePlugin.types';

export const BAZAAR_RSA_PUBLIC_KEY =
  'MIHNMA0GCSqGSIb3DQEBAQUAA4G7ADCBtwKBrwC51l6VdldfhH+mDXrMogeYOteb1u64iXvmmEA66skwoVYeaRU2FmNC6gou0ON5laOmoCzBFvHWp+kYQxAJ5AaJX5OSKp+dbTXT4K34fPJJst5tZSX8+aLvyVS5zXQDCCH71ox6tqgLjp3Iie5IaqLkNqQcxWK7ofu6zK6HiF7rHx6+tWdqAnR/mgFazy2JJbb7mTNQPHiml/05VH7RqRBEIJhg+xg/2zi8DIpzuBsCAwEAAQ==';

export const storeBilling: StoreBillingAdapter = {
  storeId: 'bazaar',
  storeDisplayName: 'کافه‌بازار',
  rsaPublicKey: BAZAAR_RSA_PUBLIC_KEY,
  initialize: () => CafebazaarPoolakey.initialize({ rsaPublicKey: BAZAAR_RSA_PUBLIC_KEY }),
  getConnectionState: () => CafebazaarPoolakey.getConnectionState(),
  getPurchaseInfo: () => CafebazaarPoolakey.getPurchaseInfo(),
  purchaseProduct: (options) => CafebazaarPoolakey.purchaseProduct(options),
  consumeProduct: (options) => CafebazaarPoolakey.consumeProduct(options),
};
