package red.line.studentsuite.feature.settings.domain

import android.content.Intent
import android.content.IntentSender
import kotlinx.coroutines.flow.Flow
import red.line.studentsuite.core.common.model.AppLanguage
import red.line.studentsuite.core.common.model.FontFamilyOption
import red.line.studentsuite.core.common.model.FontScaleOption
import red.line.studentsuite.core.common.model.ThemeMode
import red.line.studentsuite.core.common.model.UserPreferences
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.security.domain.VipEntitlementState

data class SettingsSnapshot(
  val preferences: UserPreferences = UserPreferences(),
  val vipState: VipEntitlementState = VipEntitlementState(),
)

interface SettingsRepository {
  fun observeSettings(): Flow<SettingsSnapshot>

  suspend fun updateLanguage(language: AppLanguage)

  suspend fun updateThemeMode(themeMode: ThemeMode)

  suspend fun updateFontScale(fontScale: FontScaleOption)

  suspend fun updateFontFamily(fontFamily: FontFamilyOption)

  suspend fun updateNotificationsEnabled(enabled: Boolean)

  /** Success(null) = the Pro product was already owned and has been restored. */
  suspend fun createPurchaseRequest(): AppResult<IntentSender?>

  suspend fun completePurchase(resultCode: Int, data: Intent?): AppResult<VipEntitlementState>

  suspend fun restorePurchases(): AppResult<VipEntitlementState>
}
