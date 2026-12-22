package red.line.studentsuite.core.security.domain

import android.app.Activity
import kotlinx.coroutines.flow.StateFlow
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppError
import red.line.studentsuite.core.common.result.AppResult

/**
 * Contract prepared for official Myket In-App Billing integration in a later phase.
 * Phase 1 keeps all base tools free and exposes entitlement status without performing purchases.
 */
interface BillingGateway {
  val entitlementState: StateFlow<VipEntitlementState>

  suspend fun refreshEntitlements(): AppResult<VipEntitlementState>

  fun isFeatureUnlocked(feature: VipFeature): Boolean

  fun getAvailabilityNotice(feature: VipFeature): LocalizedText

  /**
   * Opens the store purchase screen for the one-time Pro product and waits for the result.
   * If the product is already owned, the entitlement is restored without paying again.
   */
  suspend fun purchase(activity: Activity): AppResult<VipEntitlementState> =
    AppResult.Error(
      AppError.Validation(
        LocalizedText(
          fa = "پرداخت درون‌برنامه‌ای در دسترس نیست",
          en = "In-app billing is not available",
        ),
      ),
    )
}
