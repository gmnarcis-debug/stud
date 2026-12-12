package red.line.studentsuite.feature.settings.data

import android.content.Intent
import android.content.IntentSender
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import red.line.studentsuite.core.common.model.AppLanguage
import red.line.studentsuite.core.common.model.FontFamilyOption
import red.line.studentsuite.core.common.model.FontScaleOption
import red.line.studentsuite.core.common.model.ThemeMode
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.security.domain.BillingGateway
import red.line.studentsuite.core.security.domain.VipEntitlementState
import red.line.studentsuite.core.storage.preferences.UserPreferencesRepository
import red.line.studentsuite.feature.settings.domain.SettingsRepository
import red.line.studentsuite.feature.settings.domain.SettingsSnapshot

class DefaultSettingsRepository(
  private val preferencesRepository: UserPreferencesRepository,
  private val billingGateway: BillingGateway,
) : SettingsRepository {

  override fun observeSettings(): Flow<SettingsSnapshot> =
    combine(
      preferencesRepository.preferencesFlow,
      billingGateway.entitlementState,
    ) { prefs, vip ->
      SettingsSnapshot(
        preferences = prefs,
        vipState = vip,
      )
    }

  override suspend fun updateLanguage(language: AppLanguage) {
    preferencesRepository.setLanguage(language)
  }

  override suspend fun updateThemeMode(themeMode: ThemeMode) {
    preferencesRepository.setThemeMode(themeMode)
  }

  override suspend fun updateFontScale(fontScale: FontScaleOption) {
    preferencesRepository.setFontScale(fontScale)
  }

  override suspend fun updateFontFamily(fontFamily: FontFamilyOption) {
    preferencesRepository.setFontFamily(fontFamily)
  }

  override suspend fun updateNotificationsEnabled(enabled: Boolean) {
    preferencesRepository.setNotificationsEnabled(enabled)
  }

  override suspend fun createPurchaseRequest(): AppResult<IntentSender?> =
    billingGateway.createPurchaseRequest()

  override suspend fun completePurchase(resultCode: Int, data: Intent?): AppResult<VipEntitlementState> =
    billingGateway.completePurchase(resultCode, data)

  override suspend fun restorePurchases(): AppResult<VipEntitlementState> =
    billingGateway.refreshEntitlements()
}
