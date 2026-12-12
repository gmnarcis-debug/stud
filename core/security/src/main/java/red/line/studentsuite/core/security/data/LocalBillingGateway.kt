package red.line.studentsuite.core.security.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.security.domain.BillingGateway
import red.line.studentsuite.core.security.domain.BillingStoreProvider
import red.line.studentsuite.core.security.domain.SubscriptionTier
import red.line.studentsuite.core.security.domain.VipEntitlementState
import red.line.studentsuite.core.security.domain.VipFeature

class LocalBillingGateway : BillingGateway {
  private val _entitlementState = MutableStateFlow(
    VipEntitlementState(
      tier = SubscriptionTier.FREE,
      unlockedFeatures = emptySet(),
      storeProvider = BillingStoreProvider.CAFE_BAZAAR,
      isBillingIntegrationEnabled = false,
    ),
  )

  override val entitlementState: StateFlow<VipEntitlementState> = _entitlementState.asStateFlow()

  override suspend fun refreshEntitlements(): AppResult<VipEntitlementState> =
    AppResult.Success(_entitlementState.value)

  override fun isFeatureUnlocked(feature: VipFeature): Boolean =
    _entitlementState.value.unlockedFeatures.contains(feature)

  override fun getAvailabilityNotice(feature: VipFeature): LocalizedText =
    LocalizedText(
      fa = "این قابلیت در نسخه VIP و از طریق پرداخت درون‌برنامه‌ای رسمی کافه‌بازار فعال خواهد شد.",
      en = "This VIP feature is structured for official Cafe Bazaar in-app billing in upcoming phases.",
    )
}
