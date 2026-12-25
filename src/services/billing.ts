// src/services/billing.ts
import { Capacitor } from '@capacitor/core';
import { storeBilling } from '@store-billing';
import { safeFetchJson } from '../utils/apiHelper';

let isInitialized = false;

export const ensureBillingConnected = async (): Promise<boolean> => {
  if (!Capacitor.isNativePlatform()) {
    return false;
  }
  try {
    const conn = await storeBilling.getConnectionState().catch(() => ({ state: 'NOT_INITIALIZED' }));
    if (conn.state === 'CONNECTED') {
      isInitialized = true;
      return true;
    }
    const res = await storeBilling.initialize();
    isInitialized = Boolean(res.connected || res.state === 'CONNECTED');
    return isInitialized;
  } catch (error) {
    console.error(`❌ خطا در اتصال به استور ${storeBilling.storeDisplayName}:`, error);
    return false;
  }
};

export const initBilling = async () => {
  if (!Capacitor.isNativePlatform()) {
    console.log('ℹ️ Web environment detected: Native billing plugin skipped.');
    return;
  }
  const connected = await ensureBillingConnected();
  if (connected) {
    console.log(`✅ اتصال به استور ${storeBilling.storeDisplayName} با موفقیت برقرار شد`);
  }
};

/**
 * Recover any pending/unconsumed store purchases (e.g. if network dropped right after payment)
 */
export const syncPendingStorePurchases = async (deviceId: string, fingerprint?: string): Promise<boolean> => {
  if (!Capacitor.isNativePlatform() || !deviceId) {
    return false;
  }
  try {
    const connected = await ensureBillingConnected();
    if (!connected) return false;

    const info = await storeBilling.getPurchaseInfo();
    const purchases = info?.purchases || [];
    if (purchases.length === 0) return false;

    const headers: Record<string, string> = { 'Content-Type': 'application/json' };
    if (fingerprint) {
      headers['x-device-fingerprint'] = fingerprint;
    }

    let syncedAny = false;
    for (const purchase of purchases) {
      if (!purchase?.purchaseToken || !purchase?.productId) continue;

      if (purchase.productId === 'coin_5_pack' || purchase.productId === 'coin_15_pack') {
        const coinCount = purchase.productId === 'coin_15_pack' ? 15 : 5;
        await safeFetchJson('/api/buy-coins', {
          method: 'POST',
          headers,
          body: JSON.stringify({
            deviceId,
            coinCount,
            productId: purchase.productId,
            purchaseToken: purchase.purchaseToken,
            fingerprint,
          }),
        });
        await storeBilling.consumeProduct({ token: purchase.purchaseToken });
        syncedAny = true;
      } else if (purchase.productId === 'premium_1year') {
        await safeFetchJson('/api/activate-premium', {
          method: 'POST',
          headers,
          body: JSON.stringify({
            deviceId,
            purchaseToken: purchase.purchaseToken,
            fingerprint,
          }),
        });
        syncedAny = true;
      }
    }
    return syncedAny;
  } catch (error) {
    console.warn(`Pending ${storeBilling.storeId} purchase sync skipped:`, error);
    return false;
  }
};

export const syncPendingBazaarPurchases = syncPendingStorePurchases;

export const buyProduct = async (productId: string) => {
  if (!Capacitor.isNativePlatform()) {
    console.log('ℹ️ Web environment: simulating test purchase for product:', productId);
    return true;
  }
  const connected = await ensureBillingConnected();
  if (!connected) {
    throw new Error(
      `اتصال به برنامه ${storeBilling.storeDisplayName} برقرار نشد. لطفاً مطمئن شوید ${storeBilling.storeDisplayName} روی گوشی نصب و وارد حساب کاربری است.`,
    );
  }
  return storeBilling.purchaseProduct({
    productId,
    payload: 'user_' + Date.now(),
  });
};
