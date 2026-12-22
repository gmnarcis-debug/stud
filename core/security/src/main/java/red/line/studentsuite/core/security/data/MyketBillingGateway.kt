package red.line.studentsuite.core.security.data

import android.app.Activity
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import ir.myket.billingclient.IabHelper
import ir.myket.billingclient.util.IabResult
import ir.myket.billingclient.util.Inventory
import ir.myket.billingclient.util.Purchase
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppError
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.security.domain.MyketBillingConfig
import red.line.studentsuite.core.security.domain.BillingGateway
import red.line.studentsuite.core.security.domain.BillingStoreProvider
import red.line.studentsuite.core.security.domain.PurchaseSignatureVerifier
import red.line.studentsuite.core.security.domain.SubscriptionTier
import red.line.studentsuite.core.security.domain.VipEntitlementState
import red.line.studentsuite.core.security.domain.VipFeature
import kotlin.coroutines.resume

/**
 * Myket in-app billing (official SDK) for the one-time "Pro" purchase.
 *
 * - The purchase state is cached locally, so the app keeps working offline.
 * - A purchase is accepted only if its RSA signature matches the Myket public key.
 * - The SDK must be driven from the main thread.
 */
class MyketBillingGateway(
  context: Context,
  private val productId: String = MyketBillingConfig.PRODUCT_ID,
  private val rsaPublicKeyBase64: String = MyketBillingConfig.RSA_PUBLIC_KEY,
) : BillingGateway {

  private val appContext: Context = context.applicationContext
  private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val _entitlementState = MutableStateFlow(
    buildState(purchased = prefs.getBoolean(KEY_PURCHASED, false)),
  )
  override val entitlementState: StateFlow<VipEntitlementState> = _entitlementState.asStateFlow()

  private val billingMutex = Mutex()

  override suspend fun refreshEntitlements(): AppResult<VipEntitlementState> =
    billingMutex.withLock {
      withContext(Dispatchers.Main.immediate) {
        withHelper { helper ->
          queryOwnsProduct(helper)?.let(::setPurchased)
        }
        AppResult.Success(_entitlementState.value)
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
        fa = "برای فعال‌سازی این قابلیت، نسخه Pro را (یک‌بار پرداخت) از طریق مایکت تهیه کنید.",
        en = "Get Pro (one-time payment) through Myket to unlock this feature.",
      )
    }

  override suspend fun purchase(activity: Activity): AppResult<VipEntitlementState> =
    billingMutex.withLock {
      withContext(Dispatchers.Main.immediate) {
        withHelper { helper ->
          // Already owned (reinstall / another device): restore instead of paying twice.
          if (queryOwnsProduct(helper) == true) {
            setPurchased(true)
            return@withHelper AppResult.Success(_entitlementState.value)
          }
          val (result, purchase) = launchPurchase(helper, activity)
          if (result.isSuccess && purchase != null && isValidPurchase(purchase)) {
            setPurchased(true)
            return@withHelper AppResult.Success(_entitlementState.value)
          }
          // The result may be lost although the payment went through: ask the store again.
          if (queryOwnsProduct(helper) == true ||
            result.response == IabHelper.BILLING_RESPONSE_RESULT_ITEM_ALREADY_OWNED
          ) {
            setPurchased(true)
            AppResult.Success(_entitlementState.value)
          } else {
            AppResult.Error(purchaseError(result))
          }
        } ?: AppResult.Error(myketUnavailableError())
      }
    }

  /** Connects to Myket, runs [block] and disposes. Returns null if billing is not available. */
  private suspend fun <T> withHelper(block: suspend (IabHelper) -> T): T? {
    if (!isMyketInstalled()) return null
    val helper = IabHelper(appContext, rsaPublicKeyBase64)
    return try {
      val setup = withTimeoutOrNull(STORE_TIMEOUT_MS) {
        suspendCancellableCoroutine<IabResult> { continuation ->
          helper.startSetup { result ->
            if (continuation.isActive) continuation.resume(result)
          }
        }
      }
      if (setup?.isSuccess == true) block(helper) else null
    } catch (e: kotlinx.coroutines.CancellationException) {
      throw e
    } catch (_: Exception) {
      null
    } finally {
      runCatching { helper.dispose() }
    }
  }

  /** Returns true/false when the store answered, or null when the answer could not be read. */
  private suspend fun queryOwnsProduct(helper: IabHelper): Boolean? =
    withTimeoutOrNull(STORE_TIMEOUT_MS) {
      suspendCancellableCoroutine<Boolean?> { continuation ->
        helper.queryInventoryAsync(false, listOf(productId)) { result: IabResult, inventory: Inventory? ->
          if (continuation.isActive) {
            val owned = if (result.isSuccess && inventory != null) {
              inventory.getPurchase(productId)?.let(::isValidPurchase) ?: false
            } else {
              null
            }
            continuation.resume(owned)
          }
        }
      }
    }

  // No timeout here: the user may take as long as needed on the payment page.
  private suspend fun launchPurchase(helper: IabHelper, activity: Activity): Pair<IabResult, Purchase?> =
    suspendCancellableCoroutine { continuation ->
      helper.launchPurchaseFlow(
        activity,
        productId,
        { result: IabResult, purchase: Purchase? ->
          if (continuation.isActive) continuation.resume(result to purchase)
        },
        DEVELOPER_PAYLOAD,
      )
    }

  private fun isValidPurchase(purchase: Purchase): Boolean =
    purchase.sku == productId &&
      purchase.purchaseState == 0 &&
      PurchaseSignatureVerifier.verify(rsaPublicKeyBase64, purchase.originalJson, purchase.signature)

  private fun isMyketInstalled(): Boolean =
    runCatching { appContext.packageManager.getPackageInfo(MyketBillingConfig.MYKET_PACKAGE, 0) }.isSuccess

  private fun setPurchased(purchased: Boolean) {
    prefs.edit().putBoolean(KEY_PURCHASED, purchased).apply()
    _entitlementState.value = buildState(purchased)
  }

  private fun buildState(purchased: Boolean): VipEntitlementState =
    VipEntitlementState(
      tier = if (purchased) SubscriptionTier.VIP else SubscriptionTier.FREE,
      unlockedFeatures = if (purchased) VipFeature.entries.toSet() else emptySet(),
      storeProvider = BillingStoreProvider.MYKET,
      isBillingIntegrationEnabled = true,
    )

  private fun purchaseError(result: IabResult): AppError =
    if (result.response == IabHelper.BILLING_RESPONSE_RESULT_USER_CANCELED ||
      result.response == IabHelper.IABHELPER_USER_CANCELLED
    ) {
      AppError.Validation(LocalizedText(fa = "خرید لغو شد", en = "Purchase was cancelled"))
    } else {
      AppError.Validation(
        LocalizedText(
          fa = "خرید انجام نشد (کد ${result.response}). لطفاً دوباره تلاش کنید.",
          en = "The purchase could not be completed (code ${result.response}). Please try again.",
        ),
      )
    }

  private fun myketUnavailableError() = AppError.Validation(
    LocalizedText(
      fa = "مایکت نصب نیست یا در دسترس نیست. مایکت را نصب/به‌روزرسانی کنید و وارد حساب خود شوید.",
      en = "Myket is not installed or not available. Install/update it and sign in.",
    ),
  )

  private companion object {
    const val PREFS_NAME = "student_suite_billing"
    const val KEY_PURCHASED = "pro_purchased"
    const val DEVELOPER_PAYLOAD = "student_suite_pro"
    const val STORE_TIMEOUT_MS = 15_000L
  }
}
