package com.android.vending.billing;

import android.os.Bundle;

/**
 * Standard In-App Billing v3 interface implemented by Cafe Bazaar.
 * IMPORTANT: do not reorder these methods, the order defines the binder transaction codes.
 */
interface IInAppBillingService {
  int isBillingSupported(int apiVersion, String packageName, String type);

  Bundle getSkuDetails(int apiVersion, String packageName, String type, in Bundle skusBundle);

  Bundle getBuyIntent(int apiVersion, String packageName, String sku, String type, String developerPayload);

  Bundle getPurchases(int apiVersion, String packageName, String type, String continuationToken);

  int consumePurchase(int apiVersion, String packageName, String purchaseToken);
}
