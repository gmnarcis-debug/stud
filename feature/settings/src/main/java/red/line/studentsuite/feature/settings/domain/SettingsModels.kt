package red.line.studentsuite.feature.settings.domain

import android.app.Activity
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

  /** Buys Pro, or restores it if it is already owned. */
  suspend fun purchasePro(activity: Activity): AppResult<VipEntitlementState>

  suspend fun restorePurchases(): AppResult<VipEntitlementState>
}
