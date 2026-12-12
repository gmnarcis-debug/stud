package red.line.studentsuite.core.security.domain

import android.content.Intent
import android.content.IntentSender
import kotlinx.coroutines.flow.StateFlow
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppError
import red.line.studentsuite.core.common.result.AppResult

/**
 * Contract prepared for official Cafe Bazaar In-App Billing integration in a later phase.
 * Phase 1 keeps all base tools free and exposes entitlement status without performing purchases.
 */
interface BillingGateway {
  val entitlementState: StateFlow<VipEntitlementState>

  suspend fun refreshEntitlements(): AppResult<VipEntitlementState>

  fun isFeatureUnlocked(feature: VipFeature): Boolean

  fun getAvailabilityNotice(feature: VipFeature): LocalizedText

  /**
   * Prepares the store purchase screen for the one-time Pro product.
   * Success(null) means the product is already owned (entitlement has been restored).
   */
  suspend fun createPurchaseRequest(): AppResult<IntentSender?> =
    AppResult.Error(
      AppError.Validation(
        LocalizedText(
          fa = "پرداخت درون‌برنامه‌ای در دسترس نیست",
          en = "In-app billing is not available",
        ),
      ),
    )

  /** Must be called with the result of the purchase screen started from [createPurchaseRequest]. */
  suspend fun completePurchase(resultCode: Int, data: Intent?): AppResult<VipEntitlementState> =
    AppResult.Error(
      AppError.Validation(
        LocalizedText(
          fa = "پرداخت درون‌برنامه‌ای در دسترس نیست",
          en = "In-app billing is not available",
        ),
      ),
    )
}
