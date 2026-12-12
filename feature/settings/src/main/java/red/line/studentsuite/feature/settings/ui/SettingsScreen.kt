package red.line.studentsuite.feature.settings.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import red.line.studentsuite.core.common.model.AppLanguage
import red.line.studentsuite.core.common.model.AppMetadata
import red.line.studentsuite.core.common.model.FontFamilyOption
import red.line.studentsuite.core.common.model.FontScaleOption
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.model.ThemeMode
import red.line.studentsuite.core.designsystem.components.SectionHeader
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.components.VipTagChip
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.core.security.domain.VipFeature

@Composable
fun SettingsScreen(
  uiState: SettingsUiState,
  onLanguageSelected: (AppLanguage) -> Unit,
  onThemeSelected: (ThemeMode) -> Unit,
  onFontScaleSelected: (FontScaleOption) -> Unit,
  onFontFamilySelected: (FontFamilyOption) -> Unit,
  onNotificationsToggled: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val prefs = uiState.snapshot.preferences

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .testTag("settings_screen"),
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 840.dp)
        .align(Alignment.TopCenter),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item {
        SectionHeader(
          title = LocalizedText("تنظیمات برنامه", "App Settings"),
          subtitle = LocalizedText("شخصی‌سازی زبان، ظاهر، فونت و یادآورها", "Customize language, theme, font & alerts"),
        )
      }

      item {
        SettingsGroupCard(
          icon = Icons.Rounded.Language,
          title = LocalizedText("زبان و جهت نمایش", "Language & Layout Direction"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            FilterChip(
              selected = prefs.language == AppLanguage.PERSIAN,
              onClick = { onLanguageSelected(AppLanguage.PERSIAN) },
              label = { Text("فارسی (راست‌چین)") },
              modifier = Modifier
                .weight(1f)
                .testTag("lang_persian_chip"),
            )
            FilterChip(
              selected = prefs.language == AppLanguage.ENGLISH,
              onClick = { onLanguageSelected(AppLanguage.ENGLISH) },
              label = { Text("English (LTR)") },
              modifier = Modifier
                .weight(1f)
                .testTag("lang_english_chip"),
            )
          }
        }
      }

      item {
        SettingsGroupCard(
          icon = Icons.Rounded.DarkMode,
          title = LocalizedText("پوسته و تم رنگی", "Appearance & Theme"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = prefs.themeMode == ThemeMode.SYSTEM,
              onClick = { onThemeSelected(ThemeMode.SYSTEM) },
              label = { Text(localized(LocalizedText("سیستم", "System"))) },
              modifier = Modifier
                .weight(1f)
                .testTag("theme_system_chip"),
            )
            FilterChip(
              selected = prefs.themeMode == ThemeMode.LIGHT,
              onClick = { onThemeSelected(ThemeMode.LIGHT) },
              label = { Text(localized(LocalizedText("روشن", "Light"))) },
              modifier = Modifier
                .weight(1f)
                .testTag("theme_light_chip"),
            )
            FilterChip(
              selected = prefs.themeMode == ThemeMode.DARK,
              onClick = { onThemeSelected(ThemeMode.DARK) },
              label = { Text(localized(LocalizedText("تاریک", "Dark"))) },
              modifier = Modifier
                .weight(1f)
                .testTag("theme_dark_chip"),
            )
          }
        }
      }

      item {
        SettingsGroupCard(
          icon = Icons.Rounded.FontDownload,
          title = LocalizedText("تنظیمات فونت و خوانایی", "Font & Readability"),
        ) {
          Text(
            text = localized(LocalizedText("اندازه متن", "Text Size")),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = prefs.fontScale == FontScaleOption.COMPACT,
              onClick = { onFontScaleSelected(FontScaleOption.COMPACT) },
              label = { Text(localized(LocalizedText("فشرده", "Compact"))) },
              modifier = Modifier
                .weight(1f)
                .testTag("font_compact_chip"),
            )
            FilterChip(
              selected = prefs.fontScale == FontScaleOption.STANDARD,
              onClick = { onFontScaleSelected(FontScaleOption.STANDARD) },
              label = { Text(localized(LocalizedText("استاندارد", "Standard"))) },
              modifier = Modifier
                .weight(1f)
                .testTag("font_standard_chip"),
            )
            FilterChip(
              selected = prefs.fontScale == FontScaleOption.COMFORTABLE,
              onClick = { onFontScaleSelected(FontScaleOption.COMFORTABLE) },
              label = { Text(localized(LocalizedText("درشت", "Large"))) },
              modifier = Modifier
                .weight(1f)
                .testTag("font_large_chip"),
            )
          }
          Spacer(modifier = Modifier.height(12.dp))
          Text(
            text = localized(LocalizedText("فونت رابط کاربری", "UI Font Family")),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = prefs.fontFamily == FontFamilyOption.VAZIRMATN,
              onClick = { onFontFamilySelected(FontFamilyOption.VAZIRMATN) },
              label = { Text(localized(LocalizedText("وزیرمتن", "Vazirmatn"))) },
              modifier = Modifier.weight(1f),
            )
            FilterChip(
              selected = prefs.fontFamily == FontFamilyOption.PLUS_JAKARTA_SANS,
              onClick = { onFontFamilySelected(FontFamilyOption.PLUS_JAKARTA_SANS) },
              label = { Text(localized(LocalizedText("جاکارتا (انگلیسی)", "Jakarta Sans"))) },
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      item {
        SettingsGroupCard(
          icon = Icons.Rounded.NotificationsActive,
          title = LocalizedText("تنظیم اعلان و یادآور", "Notifications & Reminders"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = localized(LocalizedText("یادآور تکالیف و امتحانات", "Assignment & Exam Reminders")),
                style = MaterialTheme.typography.bodyLarge,
              )
              Text(
                text = localized(
                  LocalizedText(
                    "زمان‌بندی محلی روی دستگاه بدون نیاز به اینترنت",
                    "Local on-device scheduling without internet",
                  ),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
              checked = prefs.notificationsEnabled,
              onCheckedChange = onNotificationsToggled,
              modifier = Modifier.testTag("notifications_switch"),
            )
          }
        }
      }

      item {
        SettingsGroupCard(
          icon = Icons.Rounded.WorkspacePremium,
          title = LocalizedText("ساختار رایگان و VIP کافه‌بازار", "Free & Cafe Bazaar VIP Structure"),
          trailing = { VipTagChip() },
        ) {
          Text(
            text = localized(
              LocalizedText(
                "تمامی ابزارهای پایه دانشجویی رایگان هستند. قابلیت‌های زیر برای اتصال به پرداخت درون‌برنامه‌ای رسمی کافه‌بازار آماده شده‌اند:",
                "All core student tools are free. These features are structured for official Cafe Bazaar In-App Billing:",
              ),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(10.dp))
          VipFeature.entries.forEach { feature ->
            Text(
              text = "• ${localized(feature.title)}",
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Medium,
            )
          }
        }
      }

      item {
        SettingsGroupCard(
          icon = Icons.Rounded.RateReview,
          title = LocalizedText("کافه‌بازار", "Cafe Bazaar"),
        ) {
          OutlinedButton(
            onClick = {
              openCafeBazaarUri(
                context = context,
                bazaarUri = AppMetadata.CAFE_BAZAAR_APP_URI,
                webFallbackUrl = AppMetadata.CAFE_BAZAAR_APP_WEB_URL,
              )
            },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("rate_bazaar_button"),
          ) {
            Icon(imageVector = Icons.Rounded.RateReview, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(localized(LocalizedText("ثبت نظر در کافه‌بازار", "Rate on Cafe Bazaar")))
          }
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedButton(
            onClick = {
              openCafeBazaarUri(
                context = context,
                bazaarUri = AppMetadata.CAFE_BAZAAR_DEVELOPER_URI,
                webFallbackUrl = AppMetadata.CAFE_BAZAAR_DEVELOPER_WEB_URL,
              )
            },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("developer_apps_bazaar_button"),
          ) {
            Icon(imageVector = Icons.Rounded.Apps, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(localized(LocalizedText("دیگر برنامه‌های توسعه‌دهنده در کافه‌بازار", "More Developer Apps on Cafe Bazaar")))
          }
        }
      }

      item {
        SettingsGroupCard(
          icon = Icons.Rounded.Info,
          title = LocalizedText("درباره برنامه", "About App"),
        ) {
          AboutRow(
            label = LocalizedText("نام برنامه", "Application"),
            value = localized(LocalizedText("دستیار جامع دانشجو (Student Suite)", "Student Suite")),
          )
          HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
          AboutRow(
            label = LocalizedText("توسعه‌دهنده", "Developer"),
            value = localized(AppMetadata.DEVELOPER_NAME),
          )
          HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
          AboutRow(
            label = LocalizedText("مدیر پروژه", "Project Manager"),
            value = localized(AppMetadata.PROJECT_MANAGER),
          )
          HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
          AboutRow(
            label = LocalizedText("نسخه", "Version"),
            value = AppMetadata.VERSION_NAME,
          )
        }
      }
    }
  }
}

@Composable
private fun SettingsGroupCard(
  icon: ImageVector,
  title: LocalizedText,
  trailing: (@Composable () -> Unit)? = null,
  content: @Composable () -> Unit,
) {
  StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = localized(title),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
      }
      if (trailing != null) {
        trailing()
      }
    }
    Spacer(modifier = Modifier.height(12.dp))
    content()
  }
}

@Composable
private fun AboutRow(
  label: LocalizedText,
  value: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = localized(label),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.width(12.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.SemiBold,
    )
  }
}

private fun openCafeBazaarUri(
  context: Context,
  bazaarUri: String,
  webFallbackUrl: String,
) {
  val bazaarIntent = Intent(Intent.ACTION_VIEW, Uri.parse(bazaarUri)).apply {
    setPackage(AppMetadata.CAFE_BAZAAR_PACKAGE)
    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  }
  val launchedBazaar = runCatching {
    context.startActivity(bazaarIntent)
  }.isSuccess
  if (!launchedBazaar) {
    val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(webFallbackUrl)).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(webIntent) }
  }
}
