package red.line.studentsuite.feature.settings.ui

import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import red.line.studentsuite.core.common.model.AppLanguage
import red.line.studentsuite.core.common.model.AppMetadata
import red.line.studentsuite.core.common.model.FontFamilyOption
import red.line.studentsuite.core.common.model.FontScaleOption
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.model.ThemeMode
import red.line.studentsuite.core.designsystem.components.SectionHeader
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.core.security.domain.SubscriptionTier

@Composable
fun SettingsScreen(
  uiState: SettingsUiState,
  onLanguageSelected: (AppLanguage) -> Unit,
  onThemeSelected: (ThemeMode) -> Unit,
  onFontScaleSelected: (FontScaleOption) -> Unit,
  onFontFamilySelected: (FontFamilyOption) -> Unit,
  onNotificationsToggled: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  onBuyProClicked: ((IntentSender) -> Unit) -> Unit = {},
  onPurchaseResult: (Int, Intent?) -> Unit = { _, _ -> },
  onRestoreClicked: () -> Unit = {},
  onDismissPurchaseMessage: () -> Unit = {},
) {
  val context = LocalContext.current
  val prefs = uiState.snapshot.preferences
  val isPro = uiState.snapshot.vipState.tier == SubscriptionTier.VIP
  val purchaseLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartIntentSenderForResult(),
  ) { result -> onPurchaseResult(result.resultCode, result.data) }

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
          title = LocalizedText("نسخه Pro", "Pro Version"),
        ) {
          if (isPro) {
            Text(
              text = localized(LocalizedText("نسخه Pro فعال است. ممنون از حمایت شما!", "Pro is active. Thank you for your support!")),
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Medium,
            )
          } else {
            Button(
              onClick = {
                onBuyProClicked { sender ->
                  purchaseLauncher.launch(IntentSenderRequest.Builder(sender).build())
                }
              },
              enabled = !uiState.isPurchaseBusy,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("buy_pro_button"),
            ) {
              if (uiState.isPurchaseBusy) {
                CircularProgressIndicator(
                  modifier = Modifier.height(18.dp).width(18.dp),
                  strokeWidth = 2.dp,
                )
              } else {
                Icon(imageVector = Icons.Rounded.WorkspacePremium, contentDescription = null)
              }
              Spacer(modifier = Modifier.width(8.dp))
              Text(localized(LocalizedText("خرید نسخه Pro", "Buy Pro")))
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
              onClick = onRestoreClicked,
              enabled = !uiState.isPurchaseBusy,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("restore_purchase_button"),
            ) {
              Text(localized(LocalizedText("بازیابی خرید قبلی", "Restore previous purchase")))
            }
          }
          uiState.purchaseMessage?.let { message ->
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = localized(message),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.testTag("purchase_message"),
            )
            LaunchedEffect(message) {
              delay(6_000)
              onDismissPurchaseMessage()
            }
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
          HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
          Text(
            text = localized(
              LocalizedText(
                "دستیار جامع دانشجو مجموعه‌ای کامل از ابزارهای دانشجویی در یک برنامه است و بدون نیاز به ساخت حساب کاربری کار می‌کند. " +
                  "با جزوه‌نویس می‌توانید یادداشت‌های متنی و تصویری بنویسید و خروجی بگیرید؛ با پاورپوینت‌ساز، ارائه و اسلاید بسازید؛ " +
                  "با بخش اسناد، گزارش و مقاله بنویسید؛ و با صفحه‌گسترده، جدول و فرمول‌های محاسباتی بسازید. " +
                  "ابزارهای PDF ادغام، جداسازی و تبدیل تصویر به PDF را انجام می‌دهند و اسکنر سند، برگه‌ها را با دوربین به PDF تبدیل می‌کند. " +
                  "برنامه‌ریز درسی شامل ترم و درس، برنامه هفتگی کلاس‌ها، امتحانات، تکالیف، یادآور و محاسبه معدل با تقویم شمسی است. " +
                  "بخش مطالعه با فلش‌کارت‌های مرور فاصله‌دار، آزمون و آمار مطالعه به یادگیری شما کمک می‌کند و ماشین‌حساب علمی، آمار و تبدیل واحد در دسترس است. " +
                  "مدیریت فایل‌ها امکان پشتیبان‌گیری و بازیابی اطلاعات را فراهم می‌کند. تمام اطلاعات شما روی دستگاه خودتان ذخیره می‌شود.",
                "Student Suite brings the tools a student needs into a single app, with no account required. " +
                  "Write text and image notes and export them, build presentations, write reports and papers, and create spreadsheets with formulas. " +
                  "PDF tools merge, split and convert images to PDF, and the document scanner turns camera pages into PDF files. " +
                  "The planner covers semesters and courses, a weekly class schedule, exams, assignments, reminders and GPA with the Jalali calendar. " +
                  "The study section offers spaced-repetition flashcards, quizzes and study statistics, alongside a scientific calculator, statistics and a unit converter. " +
                  "File management provides backup and restore. All of your data is stored on your own device.",
              ),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(12.dp))
          OutlinedButton(
            onClick = { sendSupportEmail(context) },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("support_email_button"),
          ) {
            Icon(imageVector = Icons.Rounded.Email, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(localized(LocalizedText("ارتباط با پشتیبانی (ایمیل)", "Contact support (email)")))
          }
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

private fun sendSupportEmail(context: Context) {
  val intent = Intent(Intent.ACTION_SENDTO).apply {
    data = Uri.parse("mailto:")
    putExtra(Intent.EXTRA_EMAIL, arrayOf(AppMetadata.SUPPORT_EMAIL))
    putExtra(Intent.EXTRA_SUBJECT, "پشتیبانی دستیار جامع دانشجو (v${AppMetadata.VERSION_NAME})")
    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  }
  val launched = runCatching { context.startActivity(intent) }.isSuccess
  if (!launched) {
    Toast.makeText(context, "برنامه ایمیل روی دستگاه پیدا نشد", Toast.LENGTH_LONG).show()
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
