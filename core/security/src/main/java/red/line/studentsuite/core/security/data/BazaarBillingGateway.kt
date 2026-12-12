package red.line.studentsuite.core.security.data

import android.app.Activity
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.ServiceConnection
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import com.android.vending.billing.IInAppBillingService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppError
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.security.domain.BazaarBillingConfig
import red.line.studentsuite.core.security.domain.BillingGateway
import red.line.studentsuite.core.security.domain.BillingStoreProvider
import red.line.studentsuite.core.security.domain.PurchaseSignatureVerifier
import red.line.studentsuite.core.security.domain.SubscriptionTier
import red.line.studentsuite.core.security.domain.VipEntitlementState
import red.line.studentsuite.core.security.domain.VipFeature

/**
 * Cafe Bazaar In-App Billing (v3) for the one-time "Pro" purchase.
 *
 * - The purchase state is cached locally, so the app keeps working offline.
 * - Every purchase is accepted ONLY if its RSA signature matches the Bazaar public key.
 * - If Bazaar is installed and reports that the product is no longer owned (refund), the cache is cleared.
 */
class BazaarBillingGateway(
  context: Context,
  private val productId: String = BazaarBillingConfig.PRODUCT_ID,
  private val rsaPublicKeyBase64: String = BazaarBillingConfig.RSA_PUBLIC_KEY,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BillingGateway {

  private val appContext: Context = context.applicationContext
  private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val _entitlementState = MutableStateFlow(
    buildState(purchased = prefs.getBoolean(KEY_PURCHASED, false)),
  )
  override val entitlementState: StateFlow<VipEntitlementState> = _entitlementState.asStateFlow()

  private val connectMutex = Mutex()
  private val billingMutex = Mutex()

  @Volatile
  private var service: IInAppBillingService? = null

  @Volatile
  private var pendingConnection: CompletableDeferred<IInAppBillingService?>? = null

  private val connection = object : ServiceConnection {
    override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
      val connected = IInAppBillingService.Stub.asInterface(binder)
      service = connected
      pendingConnection?.complete(connected)
    }

    override fun onServiceDisconnected(name: ComponentName?) {
      service = null
    }

    override fun onBindingDied(name: ComponentName?) {
      service = null
      pendingConnection?.complete(null)
    }

    override fun onNullBinding(name: ComponentName?) {
      service = null
      pendingConnection?.complete(null)
    }
  }

  override suspend fun refreshEntitlements(): AppResult<VipEntitlementState> =
    billingMutex.withLock {
      withContext(ioDispatcher) {
        val current = AppResult.Success(_entitlementState.value)
        val billing = ensureService() ?: return@withContext current
        try {
          if (billing.isBillingSupported(API_VERSION, appContext.packageName, TYPE_INAPP) != RESULT_OK) {
            return@withContext current
          }
          val owned = queryOwnsProduct(billing) ?: return@withContext current
          setPurchased(owned)
          AppResult.Success(_entitlementState.value)
        } catch (_: Exception) {
          service = null
          current
        }
      }
    }

  override fun isFeatureUnlocked(feature: VipFeature): Boolean =
    _entitlementState.value.unlockedFeatures.contains(feature)

  override fun getAvailabilityNotice(feature: VipFeature): LocalizedText =
    if (_entitlementState.value.tier == SubscriptionTier.VIP) {
      LocalizedText(
        fa = "این قابلیت با نسخه Pro فعال است.",
        en = "This feature is unlocked with Pro.",
      )
    } else {
      LocalizedText(
        fa = "برای فعال‌سازی این قابلیت، نسخه Pro را (یک‌بار پرداخت) از طریق کافه‌بازار تهیه کنید.",
        en = "Get Pro (one-time payment) through Cafe Bazaar to unlock this feature.",
      )
    }

  override suspend fun createPurchaseRequest(): AppResult<IntentSender?> =
    billingMutex.withLock {
      withContext(ioDispatcher) {
        val billing = ensureService() ?: return@withContext AppResult.Error(bazaarUnavailableError())
        try {
          if (billing.isBillingSupported(API_VERSION, appContext.packageName, TYPE_INAPP) != RESULT_OK) {
            return@withContext AppResult.Error(bazaarUnavailableError())
          }
          // Maybe the product is already owned (reinstall / another device): restore instead of paying twice.
          if (queryOwnsProduct(billing) == true) {
            setPurchased(true)
            return@withContext AppResult.Success(null)
          }
          val buy = billing.getBuyIntent(
            API_VERSION,
            appContext.packageName,
            productId,
            TYPE_INAPP,
            DEVELOPER_PAYLOAD,
          )
          when (buy.getInt(KEY_RESPONSE_CODE, RESULT_ERROR)) {
            RESULT_OK -> {
              val pendingIntent = buy.pendingIntent(KEY_BUY_INTENT)
                ?: return@withContext AppResult.Error(genericPurchaseError())
              AppResult.Success(pendingIntent.intentSender)
            }
            RESULT_ITEM_ALREADY_OWNED -> {
              setPurchased(true)
              AppResult.Success(null)
            }
            else -> AppResult.Error(genericPurchaseError())
          }
        } catch (_: Exception) {
          service = null
          AppResult.Error(genericPurchaseError())
        }
      }
    }

  override suspend fun completePurchase(resultCode: Int, data: Intent?): AppResult<VipEntitlementState> {
    val purchaseData = data?.getStringExtra(KEY_PURCHASE_DATA)
    val signature = data?.getStringExtra(KEY_DATA_SIGNATURE)
    val responseCode = data?.getIntExtra(KEY_RESPONSE_CODE, RESULT_OK) ?: RESULT_USER_CANCELED

    if (resultCode == Activity.RESULT_OK && responseCode == RESULT_OK &&
      purchaseData != null && isValidPurchase(purchaseData, signature)
    ) {
      setPurchased(true)
      return AppResult.Success(_entitlementState.value)
    }

    // The result may have been lost or malformed although the payment went through:
    // ask the store directly before reporting a failure.
    refreshEntitlements()
    if (_entitlementState.value.tier == SubscriptionTier.VIP) {
      return AppResult.Success(_entitlementState.value)
    }

    return if (resultCode == Activity.RESULT_CANCELED || responseCode == RESULT_USER_CANCELED) {
      AppResult.Error(
        AppError.Validation(
          LocalizedText(fa = "خرید لغو شد", en = "Purchase was cancelled"),
        ),
      )
    } else {
      AppResult.Error(genericPurchaseError())
    }
  }

  /** Returns true/false when the store answered, or null when the answer could not be trusted/read. */
  private fun queryOwnsProduct(billing: IInAppBillingService): Boolean? {
    var continuationToken: String? = null
    do {
      val purchases = billing.getPurchases(
        API_VERSION,
        appContext.packageName,
        TYPE_INAPP,
        continuationToken,
      )
      if (purchases.getInt(KEY_RESPONSE_CODE, RESULT_ERROR) != RESULT_OK) return null
      val dataList = purchases.getStringArrayList(KEY_PURCHASE_DATA_LIST).orEmpty()
      val signatureList = purchases.getStringArrayList(KEY_SIGNATURE_LIST).orEmpty()
      dataList.forEachIndexed { index, purchaseData ->
        if (isValidPurchase(purchaseData, signatureList.getOrNull(index))) return true
      }
      continuationToken = purchases.getString(KEY_CONTINUATION_TOKEN)
    } while (continuationToken != null)
    return false
  }

  private fun isValidPurchase(purchaseData: String, signature: String?): Boolean {
    if (!PurchaseSignatureVerifier.verify(rsaPublicKeyBase64, purchaseData, signature)) return false
    return try {
      val json = JSONObject(purchaseData)
      val packageMatches = json.optString("packageName", appContext.packageName) == appContext.packageName
      json.optString("productId") == productId &&
        json.optInt("purchaseState", 0) == 0 &&
        packageMatches
    } catch (_: Exception) {
      false
    }
  }

  private suspend fun ensureService(): IInAppBillingService? =
    connectMutex.withLock {
      service?.let { return@withLock it }
      val deferred = CompletableDeferred<IInAppBillingService?>()
      pendingConnection = deferred
      val intent = Intent(BazaarBillingConfig.BIND_ACTION).setPackage(BazaarBillingConfig.BAZAAR_PACKAGE)
      val bound = try {
        appContext.bindService(intent, connection, Context.BIND_AUTO_CREATE)
      } catch (_: SecurityException) {
        false
      }
      if (!bound) {
        pendingConnection = null
        runCatching { appContext.unbindService(connection) }
        return@withLock null
      }
      val connected = withTimeoutOrNull(CONNECT_TIMEOUT_MS) { deferred.await() }
      pendingConnection = null
      if (connected == null) runCatching { appContext.unbindService(connection) }
      connected
    }

  private fun setPurchased(purchased: Boolean) {
    prefs.edit().putBoolean(KEY_PURCHASED, purchased).apply()
    _entitlementState.value = buildState(purchased)
  }

  private fun buildState(purchased: Boolean): VipEntitlementState =
    VipEntitlementState(
      tier = if (purchased) SubscriptionTier.VIP else SubscriptionTier.FREE,
      unlockedFeatures = if (purchased) VipFeature.entries.toSet() else emptySet(),
      storeProvider = BillingStoreProvider.CAFE_BAZAAR,
      isBillingIntegrationEnabled = true,
    )

  private fun Bundle.pendingIntent(key: String): PendingIntent? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      getParcelable(key, PendingIntent::class.java)
    } else {
      @Suppress("DEPRECATION")
      getParcelable(key)
    }

  private fun bazaarUnavailableError() = AppError.Validation(
    LocalizedText(
      fa = "کافه‌بازار نصب نیست یا در دسترس نیست. کافه‌بازار را نصب/به‌روزرسانی کنید و وارد حساب خود شوید.",
      en = "Cafe Bazaar is not installed or not available. Install/update it and sign in.",
    ),
  )

  private fun genericPurchaseError() = AppError.Validation(
    LocalizedText(
      fa = "خرید انجام نشد. لطفاً دوباره تلاش کنید.",
      en = "The purchase could not be completed. Please try again.",
    ),
  )

  private companion object {
    const val PREFS_NAME = "student_suite_billing"
    const val KEY_PURCHASED = "pro_purchased"

    const val API_VERSION = 3
    const val TYPE_INAPP = "inapp"
    const val DEVELOPER_PAYLOAD = "student_suite_pro"
    const val CONNECT_TIMEOUT_MS = 10_000L

    const val RESULT_OK = 0
    const val RESULT_USER_CANCELED = 1
    const val RESULT_ERROR = 6
    const val RESULT_ITEM_ALREADY_OWNED = 7

    const val KEY_RESPONSE_CODE = "RESPONSE_CODE"
    const val KEY_BUY_INTENT = "BUY_INTENT"
    const val KEY_PURCHASE_DATA = "INAPP_PURCHASE_DATA"
    const val KEY_DATA_SIGNATURE = "INAPP_DATA_SIGNATURE"
    const val KEY_PURCHASE_DATA_LIST = "INAPP_PURCHASE_DATA_LIST"
    const val KEY_SIGNATURE_LIST = "INAPP_DATA_SIGNATURE_LIST"
    const val KEY_CONTINUATION_TOKEN = "INAPP_CONTINUATION_TOKEN"
  }
}
