package red.line.studentsuite.feature.planner.reminder

import android.content.Context
import android.os.PowerManager
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit
import red.line.studentsuite.feature.planner.domain.ReminderItem

data class ReminderPlatformStatus(
  val notificationsEnabled: Boolean = true,
  val exactWakeRestrictedByBatteryOptimization: Boolean = false,
)

class ReminderScheduler(
  private val context: Context,
  private val nowProvider: () -> Long = { System.currentTimeMillis() },
) {

  fun uniqueWorkName(reminderId: Long): String = "student_suite_reminder_$reminderId"

  fun schedule(reminder: ReminderItem): Boolean {
    if (!reminder.isEnabled || reminder.id <= 0L) {
      cancel(reminder.id)
      return false
    }
    val delayMillis = (reminder.triggerAtMillis - nowProvider()).coerceAtLeast(0L)
    val categoryText = "${reminder.category.label.fa} / ${reminder.category.label.en}"

    val request = OneTimeWorkRequestBuilder<ReminderWorker>()
      .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
      .addTag(uniqueWorkName(reminder.id))
      .setInputData(
        workDataOf(
          ReminderWorker.KEY_REMINDER_ID to reminder.id,
          ReminderWorker.KEY_TITLE to reminder.title,
          ReminderWorker.KEY_NOTES to reminder.notes,
          ReminderWorker.KEY_CATEGORY_LABEL to categoryText,
        ),
      )
      .build()

    return runCatching {
      WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
        uniqueWorkName(reminder.id),
        ExistingWorkPolicy.REPLACE,
        request,
      )
      true
    }.getOrDefault(false)
  }

  fun cancel(reminderId: Long) {
    if (reminderId <= 0L) return
    runCatching {
      WorkManager.getInstance(context.applicationContext)
        .cancelUniqueWork(uniqueWorkName(reminderId))
    }
  }

  fun getPlatformStatus(): ReminderPlatformStatus {
    val notificationsOk = ReminderNotificationHelper.hasNotificationPermission(context)
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    val batteryRestricted = powerManager?.let {
      !it.isIgnoringBatteryOptimizations(context.packageName)
    } ?: false
    return ReminderPlatformStatus(
      notificationsEnabled = notificationsOk,
      exactWakeRestrictedByBatteryOptimization = batteryRestricted,
    )
  }
}
