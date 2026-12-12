package red.line.studentsuite.core.common.model

enum class AppLanguage(val code: String, val isRtl: Boolean) {
  PERSIAN(code = "fa", isRtl = true),
  ENGLISH(code = "en", isRtl = false);

  companion object {
    fun fromCode(code: String?): AppLanguage =
      entries.firstOrNull { it.code == code } ?: PERSIAN
  }
}

enum class ThemeMode {
  SYSTEM,
  LIGHT,
  DARK;

  companion object {
    fun fromName(name: String?): ThemeMode =
      entries.firstOrNull { it.name == name } ?: SYSTEM
  }
}

enum class FontScaleOption(val multiplier: Float) {
  COMPACT(0.92f),
  STANDARD(1.0f),
  COMFORTABLE(1.12f);

  companion object {
    fun fromName(name: String?): FontScaleOption =
      entries.firstOrNull { it.name == name } ?: STANDARD
  }
}

enum class FontFamilyOption {
  VAZIRMATN,
  PLUS_JAKARTA_SANS;

  companion object {
    fun fromName(name: String?): FontFamilyOption =
      entries.firstOrNull { it.name == name } ?: VAZIRMATN
  }
}

data class UserPreferences(
  val language: AppLanguage = AppLanguage.PERSIAN,
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val fontScale: FontScaleOption = FontScaleOption.STANDARD,
  val fontFamily: FontFamilyOption = FontFamilyOption.VAZIRMATN,
  val notificationsEnabled: Boolean = true,
  val dailyStudyGoalMinutes: Int = 120,
)

data class LocalizedText(
  val fa: String,
  val en: String,
) {
  fun resolve(language: AppLanguage): String =
    when (language) {
      AppLanguage.PERSIAN -> fa
      AppLanguage.ENGLISH -> en
    }
}
