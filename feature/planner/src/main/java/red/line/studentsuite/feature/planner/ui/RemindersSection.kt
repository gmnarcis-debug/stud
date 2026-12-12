package red.line.studentsuite.feature.planner.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import red.line.studentsuite.core.common.model.AppLanguage
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.EmptyStatePanel
import red.line.studentsuite.core.designsystem.components.SectionHeader
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.LocalAppLanguage
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.feature.planner.domain.JalaliDateConverter
import red.line.studentsuite.feature.planner.domain.ReminderCategory
import red.line.studentsuite.feature.planner.domain.ReminderItem

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemindersSection(
  uiState: PlannerUiState,
  onSaveReminder: (ReminderItem) -> Unit,
  onToggleReminder: (Long, Boolean) -> Unit,
  onDeleteReminder: (Long) -> Unit,
  onRefreshPlatformStatus: () -> Unit,
) {
  val isFa = LocalAppLanguage.current == AppLanguage.PERSIAN
  var showDialog by remember { mutableStateOf(false) }

  val permissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission(),
  ) { _ ->
    onRefreshPlatformStatus()
  }

  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    SectionHeader(
      title = LocalizedText("یادآورهای محلی", "Offline Local Reminders"),
      subtitle = LocalizedText("زمان‌بندی آفلاین با WorkManager و بازیابی پس از ریستارت", "Local WorkManager scheduling with reboot recovery"),
      trailing = {
        Button(
          onClick = { showDialog = true },
          modifier = Modifier.testTag("add_reminder_button"),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text(localized(LocalizedText("یادآور جدید", "New Reminder")))
        }
      },
    )

    if (!uiState.reminderPlatformStatus.notificationsEnabled) {
      StudentSuiteCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Rounded.NotificationsOff, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Text(
              text = localized(
                LocalizedText(
                  "مجوز ارسال اعلان فعال نیست. برای نمایش یادآورها، دسترسی اعلان را تأیید کنید.",
                  "Notification permission is disabled. Grant permission to receive reminders.",
                ),
              ),
              style = MaterialTheme.typography.bodySmall,
            )
          }
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
              onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
              modifier = Modifier.testTag("grant_notifications_button"),
            ) {
              Text(localized(LocalizedText("فعال‌سازی", "Enable")))
            }
          }
        }
      }
    }

    if (uiState.reminderPlatformStatus.exactWakeRestrictedByBatteryOptimization) {
      StudentSuiteCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
      ) {
        Text(
          text = localized(
            LocalizedText(
              "نکته سیستم: یادآورها به‌صورت محلی با WorkManager زمان‌بندی می‌شوند. در حالت صرفه‌جویی باتری، زمان دقیق تحویل ممکن است توسط سیستم‌عامل تنظیم شود.",
              "System note: Reminders use offline WorkManager scheduling; OS battery optimization may slightly defer exact wakeup time.",
            ),
          ),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    if (uiState.snapshot.reminders.isEmpty()) {
      EmptyStatePanel(
        icon = Icons.Rounded.NotificationsActive,
        title = LocalizedText("یادآوری ثبت نشده است", "No Reminders Set"),
        description = LocalizedText(
          "برای کلاس‌ها، امتحانات، تکالیف، پروژه‌ها یا کارهای شخصی یادآور بسازید.",
          "Create offline reminders for classes, exams, tasks, projects, or personal goals.",
        ),
      )
    } else {
      uiState.snapshot.reminders.forEach { reminder ->
        val zdt = Instant.ofEpochMilli(reminder.triggerAtMillis).atZone(ZoneId.systemDefault())
        val jDate = JalaliDateConverter.gregorianToJalali(zdt.toLocalDate())
        val timeText = "%02d:%02d".format(zdt.hour, zdt.minute)
        val dateText = if (isFa) "${jDate.formatVerboseFa()} - $timeText" else "${zdt.toLocalDate()} - $timeText"

        StudentSuiteCard(modifier = Modifier.fillMaxWidth().testTag("reminder_card_${reminder.id}")) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = reminder.title,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                )
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                  Text(
                    text = localized(reminder.category.label),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                  )
                }
              }
              Spacer(Modifier.height(4.dp))
              Text(
                text = dateText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
              )
              if (reminder.notes.isNotBlank()) {
                Text(
                  text = reminder.notes,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Switch(
              checked = reminder.isEnabled,
              onCheckedChange = { enabled -> onToggleReminder(reminder.id, enabled) },
              modifier = Modifier.testTag("reminder_switch_${reminder.id}"),
            )
            IconButton(onClick = { onDeleteReminder(reminder.id) }) {
              Icon(
                Icons.Rounded.Delete,
                contentDescription = localized(LocalizedText("حذف", "Delete")),
                tint = MaterialTheme.colorScheme.error,
              )
            }
          }
        }
      }
    }
  }

  if (showDialog) {
    ReminderEditorDialog(
      onDismiss = { showDialog = false },
      onConfirm = { reminder ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
          !uiState.reminderPlatformStatus.notificationsEnabled
        ) {
          permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        onSaveReminder(reminder)
        showDialog = false
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderEditorDialog(
  onDismiss: () -> Unit,
  onConfirm: (ReminderItem) -> Unit,
) {
  val today = LocalDate.now()
  val todayJ = JalaliDateConverter.gregorianToJalali(today)

  var title by remember { mutableStateOf("") }
  var notes by remember { mutableStateOf("") }
  var category by remember { mutableStateOf(ReminderCategory.ASSIGNMENT) }
  var jYear by remember { mutableStateOf(todayJ.year.toString()) }
  var jMonth by remember { mutableStateOf(todayJ.month.toString()) }
  var jDay by remember { mutableStateOf(todayJ.day.toString()) }
  var hour by remember { mutableStateOf("9") }
  var minute by remember { mutableStateOf("0") }
  var quickOffsetMinutes by remember { mutableStateOf<Long?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(localized(LocalizedText("یادآور محلی جدید", "New Local Reminder"))) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text(localized(LocalizedText("عنوان *", "Title *"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("reminder_title_input"),
        )
        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it },
          label = { Text(localized(LocalizedText("توضیحات", "Notes"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          ReminderCategory.entries.forEach { cat ->
            FilterChip(
              selected = category == cat,
              onClick = { category = cat },
              label = { Text(localized(cat.label)) },
            )
          }
        }
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          FilterChip(
            selected = quickOffsetMinutes == null,
            onClick = { quickOffsetMinutes = null },
            label = { Text(localized(LocalizedText("تاریخ و ساعت دلخواه", "Custom Date"))) },
          )
          FilterChip(
            selected = quickOffsetMinutes == 15L,
            onClick = { quickOffsetMinutes = 15L },
            label = { Text(localized(LocalizedText("۱۵ دقیقه بعد", "In 15m"))) },
          )
          FilterChip(
            selected = quickOffsetMinutes == 60L,
            onClick = { quickOffsetMinutes = 60L },
            label = { Text(localized(LocalizedText("۱ ساعت بعد", "In 1h"))) },
          )
          FilterChip(
            selected = quickOffsetMinutes == 24 * 60L,
            onClick = { quickOffsetMinutes = 24 * 60L },
            label = { Text(localized(LocalizedText("۲۴ ساعت بعد", "In 24h"))) },
          )
        }
        if (quickOffsetMinutes == null) {
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
              value = jYear,
              onValueChange = { jYear = it.filter { c -> c.isDigit() } },
              label = { Text(localized(LocalizedText("سال", "Year"))) },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = jMonth,
              onValueChange = { jMonth = it.filter { c -> c.isDigit() } },
              label = { Text(localized(LocalizedText("ماه", "Mo"))) },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier.weight(0.7f),
            )
            OutlinedTextField(
              value = jDay,
              onValueChange = { jDay = it.filter { c -> c.isDigit() } },
              label = { Text(localized(LocalizedText("روز", "Day"))) },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier.weight(0.7f),
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = hour,
              onValueChange = { hour = it.filter { c -> c.isDigit() } },
              label = { Text(localized(LocalizedText("ساعت (۰-۲۳)", "Hour"))) },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = minute,
              onValueChange = { minute = it.filter { c -> c.isDigit() } },
              label = { Text(localized(LocalizedText("دقیقه", "Min"))) },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (title.isNotBlank()) {
            val triggerMillis = if (quickOffsetMinutes != null) {
              System.currentTimeMillis() + quickOffsetMinutes!! * 60_000L
            } else {
              val jy = (jYear.toIntOrNull() ?: todayJ.year).coerceIn(1, 3000)
              val jm = (jMonth.toIntOrNull() ?: todayJ.month).coerceIn(1, 12)
              val maxD = JalaliDateConverter.jalaliMonthLength(jy, jm)
              val jd = (jDay.toIntOrNull() ?: todayJ.day).coerceIn(1, maxD)
              val gDate = JalaliDateConverter.jalaliToGregorian(jy, jm, jd)
              val mins = ((hour.toIntOrNull() ?: 9).coerceIn(0, 23)) * 60 +
                ((minute.toIntOrNull() ?: 0).coerceIn(0, 59))
              JalaliDateConverter.localDateAndMinutesToMillis(gDate, mins)
            }
            onConfirm(
              ReminderItem(
                title = title.trim(),
                notes = notes.trim(),
                category = category,
                triggerAtMillis = triggerMillis,
                isEnabled = true,
              ),
            )
          }
        },
        modifier = Modifier.testTag("confirm_reminder_button"),
      ) {
        Text(localized(LocalizedText("ثبت یادآور", "Schedule")))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(localized(LocalizedText("انصراف", "Cancel")))
      }
    },
  )
}
