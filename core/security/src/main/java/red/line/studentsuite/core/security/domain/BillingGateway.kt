package red.line.studentsuite.core.security.domain

import kotlinx.coroutines.flow.StateFlow
import red.line.studentsuite.core.common.model.LocalizedText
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
}
