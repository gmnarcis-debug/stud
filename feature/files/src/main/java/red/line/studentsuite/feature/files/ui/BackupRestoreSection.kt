package red.line.studentsuite.feature.files.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.feature.files.domain.BackupCreationResult
import red.line.studentsuite.feature.files.domain.BackupPreviewInfo
import red.line.studentsuite.feature.files.domain.BackupRestoreResult

@Composable
fun BackupRestoreSection(
  isBusy: Boolean,
  lastCreatedBackup: BackupCreationResult?,
  lastRestoreResult: BackupRestoreResult?,
  onCreateBackup: (password: String?) -> Unit,
  onSaveBackupCopyViaSaf: (BackupCreationResult) -> Unit,
  onPickBackupToRestore: () -> Unit,
) {
  var encryptBackup by remember { mutableStateOf(true) }
  var password by remember { mutableStateOf("") }
  var confirmPassword by remember { mutableStateOf("") }
  val passwordMismatch = encryptBackup && confirmPassword.isNotEmpty() && password != confirmPassword
  val canCreate = !isBusy && (!encryptBackup || (password.length >= 4 && password == confirmPassword))

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Backup,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = localized(LocalizedText("ساخت نسخه پشتیبان آفلاین", "Create Offline Backup")),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
        }
        Text(
          text = localized(
            LocalizedText(
              "تمامی درس‌ها، ترم‌ها، برنامه کلاسی، امتحانات، جزوه‌ها، تصاویر، فلش‌کارت‌ها، بانک سؤال، تاریخچه ماشین‌حساب و تنظیمات در یک آرشیو نسخهٔ ۱ با کنترل صحت SHA-256 ذخیره می‌شوند.",
              "All courses, semesters, schedules, exams, notes, media images, flashcards, question bank, calculator history and settings are archived into a v1 container with SHA-256 verification.",
            ),
          ),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.Lock,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = localized(LocalizedText("رمزنگاری با AES-256-GCM", "Encrypt with AES-256-GCM")),
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Medium,
            )
          }
          Switch(
            checked = encryptBackup,
            onCheckedChange = { encryptBackup = it },
            modifier = Modifier.testTag("backup_encrypt_switch"),
          )
        }

        if (encryptBackup) {
          OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text(localized(LocalizedText("رمز عبور (حداقل ۴ کاراکتر)", "Password (min 4 chars)"))) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("backup_password_input"),
          )
          OutlinedTextField(
            value = confirmPassword,
            onValueChange = { confirmPassword = it },
            label = { Text(localized(LocalizedText("تکرار رمز عبور", "Confirm password"))) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            isError = passwordMismatch,
            supportingText = if (passwordMismatch) {
              { Text(localized(LocalizedText("رمز عبور و تکرار آن یکسان نیستند.", "Passwords do not match."))) }
            } else {
              {
                Text(
                  localized(
                    LocalizedText(
                      "رمز عبور در هیچ جا ذخیره نمی‌شود؛ لطفاً آن را به‌خاطر بسپارید.",
                      "Passwords are never stored; keep yours safe.",
                    ),
                  ),
                )
              }
            },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("backup_confirm_password_input"),
          )
        }

        Button(
          onClick = {
            onCreateBackup(if (encryptBackup) password else null)
            password = ""
            confirmPassword = ""
          },
          enabled = canCreate,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("backup_create_button"),
        ) {
          Icon(Icons.Rounded.Backup, contentDescription = null)
          Spacer(modifier = Modifier.width(8.dp))
          Text(localized(LocalizedText("ساخت پشتیبان جدید", "Create Backup Archive")))
        }

        lastCreatedBackup?.let { created ->
          StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = created.fileName,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                )
              }
              Text(
                text = localized(
                  LocalizedText(
                    "${created.itemCountTotal} رکورد، ${created.mediaFileCount} فایل رسانه (${formatReadableBytes(created.sizeBytes)})",
                    "${created.itemCountTotal} records, ${created.mediaFileCount} media files (${formatReadableBytes(created.sizeBytes)})",
                  ),
                ),
                style = MaterialTheme.typography.bodySmall,
              )
              OutlinedButton(
                onClick = { onSaveBackupCopyViaSaf(created) },
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("backup_export_saf_button"),
              ) {
                Icon(Icons.Rounded.SaveAlt, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(localized(LocalizedText("ذخیره کپی در حافظه دلخواه (SAF)", "Save Copy via System Picker")))
              }
            }
          }
        }
      }
    }

    StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Restore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = localized(LocalizedText("بازیابی از فایل پشتیبان", "Restore from Backup")),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
        }
        Text(
          text = localized(
            LocalizedText(
              "قبل از جایگزینی اطلاعات، محتویات فایل بررسی و پیش‌نمایش نمایش داده می‌شود و در صورت تایید، یک نسخه پشتیبان ایمن خودکار نیز گرفته می‌شود.",
              "Archive integrity and contents are previewed before restoring, and an automatic safety backup of current data can be created first.",
            ),
          ),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
          onClick = onPickBackupToRestore,
          enabled = !isBusy,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("backup_select_restore_button"),
        ) {
          Icon(Icons.Rounded.FileUpload, contentDescription = null)
          Spacer(modifier = Modifier.width(8.dp))
          Text(localized(LocalizedText("انتخاب فایل پشتیبان (.ssbackup)", "Select Backup File (.ssbackup)")))
        }

        lastRestoreResult?.let { restored ->
          Text(
            text = localized(
              LocalizedText(
                "آخرین بازیابی موفق: ${restored.restoredItemTotal} رکورد و ${restored.restoredMediaCount} رسانه بازگردانی شد.",
                "Last restore completed: ${restored.restoredItemTotal} records and ${restored.restoredMediaCount} media files restored.",
              ),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupRestorePreviewDialog(
  preview: BackupPreviewInfo,
  isBusy: Boolean,
  onConfirmRestore: (password: String?, createSafetyBackup: Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  var password by remember { mutableStateOf("") }
  var createSafetyBackup by remember { mutableStateOf(true) }
  val canRestore = !isBusy &&
    preview.checksumValid &&
    preview.isVersionCompatible &&
    (!preview.isEncrypted || password.isNotEmpty())

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(localized(LocalizedText("پیش‌نمایش فایل پشتیبان", "Backup Preview")))
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = preview.fileName,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = localized(
            LocalizedText(
              "نسخه فرمت: ${preview.formatVersion} | نسخه برنامه: ${preview.appVersionName}",
              "Format v${preview.formatVersion} | App ${preview.appVersionName}",
            ),
          ),
          style = MaterialTheme.typography.bodySmall,
        )
        Text(
          text = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
            .format(Date(preview.createdAtMillis)),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (!preview.checksumValid || !preview.isVersionCompatible) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = localized(
                if (!preview.checksumValid) {
                  LocalizedText("کنترل صحت (SHA-256) ناموفق بود؛ فایل خراب است.", "SHA-256 integrity check failed.")
                } else {
                  LocalizedText("نسخه این فایل با نسخه فعلی سازگار نیست.", "Incompatible archive version.")
                },
              ),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.error,
            )
          }
        }

        val summaryCounts = preview.itemCounts.filterValues { it > 0 }
        if (summaryCounts.isNotEmpty()) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            summaryCounts.forEach { (key, count) ->
              AssistChip(
                onClick = {},
                label = { Text("${localizeCountKey(key)}: $count") },
              )
            }
            if (preview.mediaFileCount > 0) {
              AssistChip(
                onClick = {},
                label = { Text(localized(LocalizedText("رسانه: ${preview.mediaFileCount}", "Media: ${preview.mediaFileCount}"))) },
              )
            }
          }
        }

        if (preview.isEncrypted) {
          Spacer(modifier = Modifier.height(2.dp))
          OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text(localized(LocalizedText("رمز عبور پشتیبان", "Backup Password"))) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("restore_password_input"),
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Checkbox(
            checked = createSafetyBackup,
            onCheckedChange = { createSafetyBackup = it },
          )
          Text(
            text = localized(
              LocalizedText(
                "گرفتن پشتیبان ایمن قبل از بازیابی",
                "Create safety backup before restoring",
              ),
            ),
            style = MaterialTheme.typography.bodySmall,
          )
        }

        Text(
          text = localized(
            LocalizedText(
              "تایید بازیابی داده‌های فعلی را با محتوای این پشتیبان جایگزین می‌کند.",
              "Confirming replaces current records atomically with this backup.",
            ),
          ),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirmRestore(if (preview.isEncrypted) password else null, createSafetyBackup) },
        enabled = canRestore,
        modifier = Modifier.testTag("backup_confirm_restore_button"),
      ) {
        Text(localized(LocalizedText("تایید و بازیابی", "Confirm Restore")))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(localized(LocalizedText("انصراف", "Cancel")))
      }
    },
  )
}

@Composable
private fun localizeCountKey(key: String): String =
  when (key) {
    "semesters" -> localized(LocalizedText("ترم", "Semesters"))
    "courses" -> localized(LocalizedText("درس", "Courses"))
    "notes" -> localized(LocalizedText("دفترچه", "Notebooks"))
    "notebookPages" -> localized(LocalizedText("صفحه جزوه", "Pages"))
    "studyTasks" -> localized(LocalizedText("تکلیف", "Tasks"))
    "studyDecks" -> localized(LocalizedText("دسته کارت", "Decks"))
    "flashcards" -> localized(LocalizedText("فلش‌کارت", "Cards"))
    "questions" -> localized(LocalizedText("سؤال", "Questions"))
    "exams" -> localized(LocalizedText("امتحان", "Exams"))
    "schedules" -> localized(LocalizedText("برنامه", "Classes"))
    else -> key
  }

fun formatReadableBytes(bytes: Long): String {
  if (bytes < 1024L) return "$bytes B"
  val kb = bytes / 1024.0
  if (kb < 1024.0) return String.format(java.util.Locale.US, "%.1f KB", kb)
  val mb = kb / 1024.0
  return String.format(java.util.Locale.US, "%.2f MB", mb)
}
