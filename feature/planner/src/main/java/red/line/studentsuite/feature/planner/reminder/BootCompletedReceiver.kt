package red.line.studentsuite.feature.planner.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import red.line.studentsuite.core.database.StudentSuiteDatabase
import red.line.studentsuite.feature.planner.domain.ReminderCategory
import red.line.studentsuite.feature.planner.domain.ReminderItem

class BootCompletedReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return

    val pendingResult = goAsync()
    val appContext = context.applicationContext
    CoroutineScope(Dispatchers.IO).launch {
      var db: StudentSuiteDatabase? = null
      try {
        db = StudentSuiteDatabase.create(appContext)
        val dao = db.plannerDao()
        val scheduler = ReminderScheduler(appContext)
        val futureReminders = dao.getActiveFutureReminders(System.currentTimeMillis())
        futureReminders.forEach { entity ->
          val category = ReminderCategory.entries.firstOrNull { it.name == entity.category }
            ?: ReminderCategory.PERSONAL
          scheduler.schedule(
            ReminderItem(
              id = entity.id,
              title = entity.title,
              notes = entity.notes,
              category = category,
              triggerAtMillis = entity.triggerAtMillis,
              referenceId = entity.referenceId,
              isEnabled = entity.isEnabled,
              useExactAlarm = entity.useExactAlarm,
              workRequestTag = entity.workRequestTag,
              createdAtMillis = entity.createdAtMillis,
            ),
          )
        }
      } finally {
        db?.close()
        pendingResult.finish()
      }
    }
  }
}
