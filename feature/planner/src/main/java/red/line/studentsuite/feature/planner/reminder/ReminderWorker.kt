package red.line.studentsuite.feature.planner.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import red.line.studentsuite.core.storage.preferences.DataStoreUserPreferencesRepository

class ReminderWorker(
  appContext: Context,
  workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    val reminderId = inputData.getLong(KEY_REMINDER_ID, 0L)
    val title = inputData.getString(KEY_TITLE).orEmpty().ifBlank { "یادآور | Reminder" }
    val notes = inputData.getString(KEY_NOTES).orEmpty()
    val categoryLabel = inputData.getString(KEY_CATEGORY_LABEL).orEmpty()

    // Respect the in-app "notifications" switch from Settings.
    val notificationsAllowed = runCatching {
      DataStoreUserPreferencesRepository(applicationContext).preferencesFlow.first().notificationsEnabled
    }.getOrDefault(true)
    if (!notificationsAllowed) return Result.success()

    ReminderNotificationHelper.showReminderNotification(
      context = applicationContext,
      reminderId = reminderId,
      title = title,
      notes = notes,
      categoryLabel = categoryLabel,
    )
    return Result.success()
  }

  companion object {
    const val KEY_REMINDER_ID = "reminder_id"
    const val KEY_TITLE = "reminder_title"
    const val KEY_NOTES = "reminder_notes"
    const val KEY_CATEGORY_LABEL = "reminder_category_label"
  }
}
