package red.line.studentsuite.core.storage.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import red.line.studentsuite.core.common.dispatchers.AppDispatchers
import red.line.studentsuite.core.common.model.AppLanguage
import red.line.studentsuite.core.common.model.FontFamilyOption
import red.line.studentsuite.core.common.model.FontScaleOption
import red.line.studentsuite.core.common.model.ThemeMode
import red.line.studentsuite.core.common.model.UserPreferences

private val Context.studentSuitePreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "student_suite_user_prefs",
)

class DataStoreUserPreferencesRepository(
  private val context: Context,
  private val dispatchers: AppDispatchers = AppDispatchers(),
) : UserPreferencesRepository {

  private object Keys {
    val LANGUAGE_CODE = stringPreferencesKey("language_code")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val FONT_SCALE = stringPreferencesKey("font_scale")
    val FONT_FAMILY = stringPreferencesKey("font_family")
    val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
    val DAILY_STUDY_GOAL_MINUTES = intPreferencesKey("daily_study_goal_minutes")
  }

  override val preferencesFlow: Flow<UserPreferences> =
    context.studentSuitePreferencesDataStore.data
      .catch { exception ->
        if (exception is IOException) {
          emit(emptyPreferences())
        } else {
          throw exception
        }
      }
      .map { prefs ->
        UserPreferences(
          language = AppLanguage.fromCode(prefs[Keys.LANGUAGE_CODE]),
          themeMode = ThemeMode.fromName(prefs[Keys.THEME_MODE]),
          fontScale = FontScaleOption.fromName(prefs[Keys.FONT_SCALE]),
          fontFamily = FontFamilyOption.fromName(prefs[Keys.FONT_FAMILY]),
          notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
          dailyStudyGoalMinutes = (prefs[Keys.DAILY_STUDY_GOAL_MINUTES] ?: 120).coerceIn(15, 720),
        )
      }

  override suspend fun setLanguage(language: AppLanguage) {
    withContext(dispatchers.io) {
      context.studentSuitePreferencesDataStore.edit { prefs ->
        prefs[Keys.LANGUAGE_CODE] = language.code
      }
    }
  }

  override suspend fun setThemeMode(themeMode: ThemeMode) {
    withContext(dispatchers.io) {
      context.studentSuitePreferencesDataStore.edit { prefs ->
        prefs[Keys.THEME_MODE] = themeMode.name
      }
    }
  }

  override suspend fun setFontScale(fontScale: FontScaleOption) {
    withContext(dispatchers.io) {
      context.studentSuitePreferencesDataStore.edit { prefs ->
        prefs[Keys.FONT_SCALE] = fontScale.name
      }
    }
  }

  override suspend fun setFontFamily(fontFamily: FontFamilyOption) {
    withContext(dispatchers.io) {
      context.studentSuitePreferencesDataStore.edit { prefs ->
        prefs[Keys.FONT_FAMILY] = fontFamily.name
      }
    }
  }

  override suspend fun setNotificationsEnabled(enabled: Boolean) {
    withContext(dispatchers.io) {
      context.studentSuitePreferencesDataStore.edit { prefs ->
        prefs[Keys.NOTIFICATIONS_ENABLED] = enabled
      }
    }
  }

  override suspend fun setDailyStudyGoalMinutes(minutes: Int) {
    withContext(dispatchers.io) {
      context.studentSuitePreferencesDataStore.edit { prefs ->
        prefs[Keys.DAILY_STUDY_GOAL_MINUTES] = minutes.coerceIn(15, 720)
      }
    }
  }

  override suspend fun restorePreferences(preferences: UserPreferences) {
    withContext(dispatchers.io) {
      context.studentSuitePreferencesDataStore.edit { prefs ->
        prefs[Keys.LANGUAGE_CODE] = preferences.language.code
        prefs[Keys.THEME_MODE] = preferences.themeMode.name
        prefs[Keys.FONT_SCALE] = preferences.fontScale.name
        prefs[Keys.FONT_FAMILY] = preferences.fontFamily.name
        prefs[Keys.NOTIFICATIONS_ENABLED] = preferences.notificationsEnabled
        prefs[Keys.DAILY_STUDY_GOAL_MINUTES] = preferences.dailyStudyGoalMinutes.coerceIn(15, 720)
      }
    }
  }
}
