package ir.eblaghyar.app;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import ir.myket.billingclient.IabHelper;
import ir.myket.billingclient.util.IabResult;
import ir.myket.billingclient.util.Inventory;
import ir.myket.billingclient.util.Purchase;

@CapacitorPlugin(name = "MyketBilling")
public class MyketBillingPlugin extends Plugin {

    private static final String MYKET_PACKAGE_NAME = "ir.mservices.market";

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Map<String, Purchase> knownPurchases = new ConcurrentHashMap<>();

    private IabHelper iabHelper;
    private boolean isConnected = false;
    private boolean isInitializing = false;
    private String configuredPublicKey;

    private void runOnMain(Runnable runnable) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runnable.run();
        } else {
            mainHandler.post(runnable);
        }
    }

    private boolean isMyketInstalled(Context context) {
        if (context == null) {
            return false;
        }
        try {
            context.getPackageManager().getApplicationInfo(MYKET_PACKAGE_NAME, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private JSObject toPurchaseJson(Purchase purchase) {
        JSObject obj = new JSObject();
        obj.put("productId", purchase.getSku());
        obj.put("purchaseToken", purchase.getToken());
        obj.put("orderId", purchase.getOrderId());
        obj.put("payload", purchase.getDeveloperPayload());
        obj.put("purchaseTime", purchase.getPurchaseTime());
        obj.put("purchaseState", purchase.getPurchaseState());
        return obj;
    }

    private void disposeHelperInternal() {
        isConnected = false;
        isInitializing = false;
        if (iabHelper != null) {
            try {
                iabHelper.dispose();
            } catch (Exception ignored) {
            }
            iabHelper = null;
        }
    }

    @PluginMethod
    public void initialize(PluginCall call) {
        String publicKey = call.getString("rsaPublicKey");
        if (publicKey == null || publicKey.trim().isEmpty()) {
            call.reject("کلید عمومی مایکت تنظیم نشده است.");
            return;
        }

        runOnMain(() -> {
            Context context = getContext();
            if (!isMyketInstalled(context)) {
                disposeHelperInternal();
                JSObject res = new JSObject();
                res.put("connected", false);
                res.put("state", "DISCONNECTED");
                res.put("message", "برنامه مایکت روی دستگاه نصب نیست.");
                call.resolve(res);
                return;
            }

            if (iabHelper != null && isConnected && publicKey.equals(configuredPublicKey)) {
                JSObject res = new JSObject();
                res.put("connected", true);
                res.put("state", "CONNECTED");
                call.resolve(res);
                return;
            }

            if (isInitializing) {
                JSObject res = new JSObject();
                res.put("connected", isConnected);
                res.put("state", isConnected ? "CONNECTED" : "INITIALIZING");
                call.resolve(res);
                return;
            }

            disposeHelperInternal();
            configuredPublicKey = publicKey;
            isInitializing = true;

            try {
                iabHelper = new IabHelper(context, publicKey);
                AtomicBoolean settled = new AtomicBoolean(false);

                iabHelper.startSetup(new IabHelper.OnIabSetupFinishedListener() {
                    @Override
                    public void onIabSetupFinished(IabResult result) {
                        if (!settled.compareAndSet(false, true)) {
                            return;
                        }
                        isInitializing = false;
                        if (result != null && result.isSuccess() && isMyketInstalled(getContext())) {
                            isConnected = true;
                            JSObject res = new JSObject();
                            res.put("connected", true);
                            res.put("state", "CONNECTED");
                            call.resolve(res);
                        } else {
                            disposeHelperInternal();
                            JSObject res = new JSObject();
                            res.put("connected", false);
                            res.put("state", "DISCONNECTED");
                            res.put("message", result != null ? result.getMessage() : "اتصال به مایکت برقرار نشد.");
                            call.resolve(res);
                        }
                    }
                });
            } catch (Exception e) {
                disposeHelperInternal();
                call.reject("خطا در راه‌اندازی پرداخت مایکت: " + e.getMessage());
            }
        });
    }

    @PluginMethod
    public void getConnectionState(PluginCall call) {
        runOnMain(() -> {
            boolean connected = iabHelper != null && isConnected && isMyketInstalled(getContext());
            JSObject res = new JSObject();
            res.put("state", connected ? "CONNECTED" : "DISCONNECTED");
            call.resolve(res);
        });
    }

    @PluginMethod
    public void getPurchaseInfo(PluginCall call) {
        runOnMain(() -> {
            if (iabHelper == null || !isConnected || !isMyketInstalled(getContext())) {
                call.reject("اتصال به مایکت برقرار نیست.");
                return;
            }

            try {
                iabHelper.queryInventoryAsync(false, new IabHelper.QueryInventoryFinishedListener() {
                    @Override
                    public void onQueryInventoryFinished(IabResult result, Inventory inv) {
                        if (result == null || result.isFailure() || inv == null) {
                            call.reject("خطا در استعلام خریدهای مایکت.");
                            return;
                        }

                        JSArray purchasesArray = new JSArray();
                        List<Purchase> allPurchases = inv.getAllPurchases();
                        if (allPurchases != null) {
                            for (Purchase p : allPurchases) {
                                if (p != null && p.getToken() != null && !p.getToken().isEmpty()) {
                                    knownPurchases.put(p.getToken(), p);
                                    purchasesArray.put(toPurchaseJson(p));
                                }
                            }
                        }

                        JSObject res = new JSObject();
                        res.put("purchases", purchasesArray);
                        call.resolve(res);
                    }
                });
            } catch (Exception e) {
                call.reject("خطا در دریافت لیست خریدهای مایکت: " + e.getMessage());
            }
        });
    }

    @PluginMethod
    public void purchaseProduct(PluginCall call) {
        String productId = call.getString("productId");
        String payload = call.getString("payload", "");

        if (productId == null || productId.trim().isEmpty()) {
            call.reject("شناسه محصول نامعتبر است.");
            return;
        }

        runOnMain(() -> {
            Activity activity = getActivity();
            if (activity == null) {
                call.reject("صفحه فعال برنامه در دسترس نیست.");
                return;
            }
            if (iabHelper == null || !isConnected || !isMyketInstalled(activity)) {
                call.reject("اتصال به برنامه مایکت برقرار نشد. لطفاً مطمئن شوید مایکت روی گوشی نصب و وارد حساب کاربری است.");
                return;
            }

            AtomicBoolean settled = new AtomicBoolean(false);
            try {
                iabHelper.launchPurchaseFlow(
                    activity,
                    productId,
                    IabHelper.ITEM_TYPE_INAPP,
                    new IabHelper.OnIabPurchaseFinishedListener() {
                        @Override
                        public void onIabPurchaseFinished(IabResult result, Purchase purchase) {
                            if (!settled.compareAndSet(false, true)) {
                                return;
                            }

                            if (result == null) {
                                call.reject("پاسخی از درگاه مایکت دریافت نشد.");
                                return;
                            }

                            int code = result.getResponse();
                            if (code == IabHelper.BILLING_RESPONSE_RESULT_USER_CANCELED
                                || code == IabHelper.IABHELPER_USER_CANCELLED) {
                                JSObject cancelled = new JSObject();
                                cancelled.put("state", "CANCELLED");
                                call.resolve(cancelled);
                                return;
                            }

                            if (code == IabHelper.BILLING_RESPONSE_RESULT_ITEM_ALREADY_OWNED) {
                                recoverOwnedProduct(productId, call);
                                return;
                            }

                            if (result.isFailure() || purchase == null) {
                                call.reject("پرداخت در مایکت تکمیل نشد: " + result.getMessage());
                                return;
                            }

                            if (purchase.getToken() != null && !purchase.getToken().isEmpty()) {
                                knownPurchases.put(purchase.getToken(), purchase);
                            }

                            JSObject res = new JSObject();
                            res.put("state", "PURCHASED");
                            res.put("purchase", toPurchaseJson(purchase));
                            call.resolve(res);
                        }
                    },
                    payload
                );
            } catch (Exception e) {
                if (settled.compareAndSet(false, true)) {
                    call.reject("خطا در شروع فرآیند خرید مایکت: " + e.getMessage());
                }
            }
        });
    }

    private void recoverOwnedProduct(String productId, PluginCall call) {
        if (iabHelper == null || !isConnected) {
            call.reject("این بسته قبلاً خریداری شده است. لطفاً برنامه را مجدداً باز کنید.");
            return;
        }
        try {
            iabHelper.queryInventoryAsync(false, new IabHelper.QueryInventoryFinishedListener() {
                @Override
                public void onQueryInventoryFinished(IabResult result, Inventory inv) {
                    if (result != null && result.isSuccess() && inv != null) {
                        Purchase existing = inv.getPurchase(productId);
                        if (existing != null && existing.getToken() != null && !existing.getToken().isEmpty()) {
                            knownPurchases.put(existing.getToken(), existing);
                            JSObject res = new JSObject();
                            res.put("state", "PURCHASED");
                            res.put("purchase", toPurchaseJson(existing));
                            call.resolve(res);
                            return;
                        }
                    }
                    call.reject("این بسته قبلاً خریداری شده و در حال بازیابی است. لطفاً برنامه را بسته و دوباره باز کنید.");
                }
            });
        } catch (Exception e) {
            call.reject("این بسته قبلاً خریداری شده است: " + e.getMessage());
        }
    }

    @PluginMethod
    public void consumeProduct(PluginCall call) {
        String token = call.getString("token");
        if (token == null || token.trim().isEmpty()) {
            call.reject("توکن خرید برای مصرف کردن نامعتبر است.");
            return;
        }

        runOnMain(() -> {
            if (iabHelper == null || !isConnected) {
                call.reject("اتصال به مایکت برای ثبت نهایی مصرف خرید برقرار نیست.");
                return;
            }

            Purchase cached = knownPurchases.get(token);
            if (cached != null) {
                consumePurchaseObject(cached, token, call);
                return;
            }

            try {
                iabHelper.queryInventoryAsync(false, new IabHelper.QueryInventoryFinishedListener() {
                    @Override
                    public void onQueryInventoryFinished(IabResult result, Inventory inv) {
                        if (result == null || result.isFailure() || inv == null) {
                            call.reject("خطا در یافتن خرید برای مصرف در مایکت.");
                            return;
                        }

                        Purchase found = null;
                        List<Purchase> allPurchases = inv.getAllPurchases();
                        if (allPurchases != null) {
                            for (Purchase p : allPurchases) {
                                if (p != null && token.equals(p.getToken())) {
                                    found = p;
                                    break;
                                }
                            }
                        }

                        if (found == null) {
                            JSObject res = new JSObject();
                            res.put("consumed", true);
                            call.resolve(res);
                            return;
                        }

                        consumePurchaseObject(found, token, call);
                    }
                });
            } catch (Exception e) {
                call.reject("خطا در جستجوی خرید برای مصرف: " + e.getMessage());
            }
        });
    }

    private void consumePurchaseObject(Purchase purchase, String token, PluginCall call) {
        try {
            iabHelper.consumeAsync(purchase, new IabHelper.OnConsumeFinishedListener() {
                @Override
                public void onConsumeFinished(Purchase consumedPurchase, IabResult result) {
                    if (result != null && result.isSuccess()) {
                        knownPurchases.remove(token);
                        JSObject res = new JSObject();
                        res.put("consumed", true);
                        call.resolve(res);
                    } else {
                        call.reject("خطا در مصرف بسته مایکت: " + (result != null ? result.getMessage() : ""));
                    }
                }
            });
        } catch (Exception e) {
            call.reject("خطا در مصرف خرید مایکت: " + e.getMessage());
        }
    }

    @Override
    protected void handleOnDestroy() {
        runOnMain(this::disposeHelperInternal);
        super.handleOnDestroy();
    }
}
