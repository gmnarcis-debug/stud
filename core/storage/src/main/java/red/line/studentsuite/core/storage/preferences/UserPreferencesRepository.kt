package red.line.studentsuite.core.storage.preferences

import kotlinx.coroutines.flow.Flow
import red.line.studentsuite.core.common.model.AppLanguage
import red.line.studentsuite.core.common.model.FontFamilyOption
import red.line.studentsuite.core.common.model.FontScaleOption
import red.line.studentsuite.core.common.model.ThemeMode
import red.line.studentsuite.core.common.model.UserPreferences

interface UserPreferencesRepository {
  val preferencesFlow: Flow<UserPreferences>

  suspend fun setLanguage(language: AppLanguage)

  suspend fun setThemeMode(themeMode: ThemeMode)

  suspend fun setFontScale(fontScale: FontScaleOption)

  suspend fun setFontFamily(fontFamily: FontFamilyOption)

  suspend fun setNotificationsEnabled(enabled: Boolean)

  suspend fun setDailyStudyGoalMinutes(minutes: Int)

  suspend fun restorePreferences(preferences: UserPreferences)
}
