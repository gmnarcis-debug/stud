package red.line.studentsuite.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import red.line.studentsuite.core.common.model.AppLanguage
import red.line.studentsuite.core.common.model.FontFamilyOption
import red.line.studentsuite.core.common.model.FontScaleOption
import red.line.studentsuite.core.designsystem.R

val VazirmatnFontFamily = FontFamily(
  Font(R.font.vazirmatn, FontWeight.Normal),
)

val PlusJakartaSansFontFamily = FontFamily(
  Font(R.font.plus_jakarta_sans, FontWeight.Normal),
)

val JetBrainsMonoFontFamily = FontFamily(
  Font(R.font.jetbrains_mono, FontWeight.Normal),
)

fun buildStudentTypography(
  language: AppLanguage,
  fontFamilyOption: FontFamilyOption,
  fontScaleOption: FontScaleOption,
): Typography {
  val activeFamily = when {
    language == AppLanguage.PERSIAN -> VazirmatnFontFamily
    fontFamilyOption == FontFamilyOption.PLUS_JAKARTA_SANS -> PlusJakartaSansFontFamily
    else -> VazirmatnFontFamily
  }
  val scale = fontScaleOption.multiplier
  return Typography(
    displaySmall = TextStyle(
      fontFamily = activeFamily,
      fontWeight = FontWeight.Bold,
      fontSize = (32f * scale).sp,
      lineHeight = (40f * scale).sp,
    ),
    headlineMedium = TextStyle(
      fontFamily = activeFamily,
      fontWeight = FontWeight.Bold,
      fontSize = (26f * scale).sp,
      lineHeight = (34f * scale).sp,
    ),
    headlineSmall = TextStyle(
      fontFamily = activeFamily,
      fontWeight = FontWeight.SemiBold,
      fontSize = (22f * scale).sp,
      lineHeight = (30f * scale).sp,
    ),
    titleLarge = TextStyle(
      fontFamily = activeFamily,
      fontWeight = FontWeight.Bold,
      fontSize = (20f * scale).sp,
      lineHeight = (28f * scale).sp,
    ),
    titleMedium = TextStyle(
      fontFamily = activeFamily,
      fontWeight = FontWeight.SemiBold,
      fontSize = (16f * scale).sp,
      lineHeight = (24f * scale).sp,
    ),
    titleSmall = TextStyle(
      fontFamily = activeFamily,
      fontWeight = FontWeight.Medium,
      fontSize = (14f * scale).sp,
      lineHeight = (20f * scale).sp,
    ),
    bodyLarge = TextStyle(
      fontFamily = activeFamily,
      fontWeight = FontWeight.Normal,
      fontSize = (15f * scale).sp,
      lineHeight = (23f * scale).sp,
    ),
    bodyMedium = TextStyle(
      fontFamily = activeFamily,
      fontWeight = FontWeight.Normal,
      fontSize = (13.5f * scale).sp,
      lineHeight = (20f * scale).sp,
    ),
    bodySmall = TextStyle(
      fontFamily = activeFamily,
      fontWeight = FontWeight.Normal,
      fontSize = (12f * scale).sp,
      lineHeight = (18f * scale).sp,
    ),
    labelLarge = TextStyle(
      fontFamily = activeFamily,
      fontWeight = FontWeight.SemiBold,
      fontSize = (13.5f * scale).sp,
      lineHeight = (19f * scale).sp,
    ),
    labelMedium = TextStyle(
      fontFamily = activeFamily,
      fontWeight = FontWeight.Medium,
      fontSize = (12f * scale).sp,
      lineHeight = (16f * scale).sp,
    ),
    labelSmall = TextStyle(
      fontFamily = activeFamily,
      fontWeight = FontWeight.Medium,
      fontSize = (10.5f * scale).sp,
      lineHeight = (14f * scale).sp,
    ),
  )
}
