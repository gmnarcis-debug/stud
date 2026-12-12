package red.line.studentsuite.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import red.line.studentsuite.core.common.model.AppLanguage
import red.line.studentsuite.core.common.model.FontFamilyOption
import red.line.studentsuite.core.common.model.FontScaleOption
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.model.ThemeMode
import red.line.studentsuite.core.common.model.UserPreferences

val LightColorScheme = lightColorScheme(
  primary = IndigoPrimaryLight,
  onPrimary = OnIndigoPrimaryLight,
  primaryContainer = IndigoContainerLight,
  onPrimaryContainer = OnIndigoContainerLight,
  secondary = VioletSecondaryLight,
  onSecondary = OnVioletSecondaryLight,
  secondaryContainer = VioletContainerLight,
  onSecondaryContainer = OnVioletContainerLight,
  tertiary = AzureTertiaryLight,
  onTertiary = OnAzureTertiaryLight,
  tertiaryContainer = AzureContainerLight,
  onTertiaryContainer = OnAzureContainerLight,
  background = BackgroundLight,
  onBackground = OnBackgroundLight,
  surface = SurfaceLight,
  onSurface = OnSurfaceLight,
  surfaceVariant = SurfaceVariantLight,
  onSurfaceVariant = OnSurfaceVariantLight,
  outline = OutlineLight,
  outlineVariant = OutlineVariantLight,
)

val DarkColorScheme = darkColorScheme(
  primary = IndigoPrimaryDark,
  onPrimary = OnIndigoPrimaryDark,
  primaryContainer = IndigoContainerDark,
  onPrimaryContainer = OnIndigoContainerDark,
  secondary = VioletSecondaryDark,
  onSecondary = OnVioletSecondaryDark,
  secondaryContainer = VioletContainerDark,
  onSecondaryContainer = OnVioletContainerDark,
  tertiary = AzureTertiaryDark,
  onTertiary = OnAzureTertiaryDark,
  tertiaryContainer = AzureContainerDark,
  onTertiaryContainer = OnAzureContainerDark,
  background = BackgroundDark,
  onBackground = OnBackgroundDark,
  surface = SurfaceDark,
  onSurface = OnSurfaceDark,
  surfaceVariant = SurfaceVariantDark,
  onSurfaceVariant = OnSurfaceVariantDark,
  outline = OutlineDark,
  outlineVariant = OutlineVariantDark,
)

val StudentSuiteShapes = Shapes(
  extraSmall = RoundedCornerShape(8.dp),
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(18.dp),
  large = RoundedCornerShape(24.dp),
  extraLarge = RoundedCornerShape(32.dp),
)

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.PERSIAN }

@Composable
@ReadOnlyComposable
fun localized(text: LocalizedText): String = text.resolve(LocalAppLanguage.current)

@Composable
fun StudentSuiteTheme(
  userPreferences: UserPreferences = UserPreferences(),
  content: @Composable () -> Unit,
) {
  val isDark = when (userPreferences.themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
  }
  val colorScheme = if (isDark) DarkColorScheme else LightColorScheme
  val layoutDirection = if (userPreferences.language.isRtl) {
    LayoutDirection.Rtl
  } else {
    LayoutDirection.Ltr
  }
  val typography = buildStudentTypography(
    language = userPreferences.language,
    fontFamilyOption = userPreferences.fontFamily,
    fontScaleOption = userPreferences.fontScale,
  )

  CompositionLocalProvider(
    LocalAppLanguage provides userPreferences.language,
    LocalLayoutDirection provides layoutDirection,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = typography,
      shapes = StudentSuiteShapes,
      content = content,
    )
  }
}
