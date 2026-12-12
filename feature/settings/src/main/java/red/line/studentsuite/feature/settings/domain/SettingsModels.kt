package red.line.studentsuite.feature.settings.domain

import kotlinx.coroutines.flow.Flow
import red.line.studentsuite.core.common.model.AppLanguage
import red.line.studentsuite.core.common.model.FontFamilyOption
import red.line.studentsuite.core.common.model.FontScaleOption
import red.line.studentsuite.core.common.model.ThemeMode
import red.line.studentsuite.core.common.model.UserPreferences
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
}
