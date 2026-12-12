package red.line.studentsuite.feature.planner.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object ReminderNotificationHelper {
  const val CHANNEL_ID = "student_suite_reminders"
  private const val CHANNEL_NAME = "یادآورهای دانشگاهی | Academic Reminders"
  private const val CHANNEL_DESC = "اعلان‌های آفلاین کلاس، امتحان، تکلیف و پروژه"

  fun ensureChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        ?: return
      if (manager.getNotificationChannel(CHANNEL_ID) == null) {
        val channel = NotificationChannel(
          CHANNEL_ID,
          CHANNEL_NAME,
          NotificationManager.IMPORTANCE_HIGH,
        ).apply {
          description = CHANNEL_DESC
          enableVibration(true)
        }
        manager.createNotificationChannel(channel)
      }
    }
  }

  fun hasNotificationPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
      if (!granted) return false
    }
    return NotificationManagerCompat.from(context).areNotificationsEnabled()
  }

  fun showReminderNotification(
    context: Context,
    reminderId: Long,
    title: String,
    notes: String,
    categoryLabel: String,
  ): Boolean {
    if (!hasNotificationPermission(context)) {
      return false
    }
    ensureChannel(context)

    val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
    val contentPendingIntent = launchIntent?.let { intent ->
      PendingIntent.getActivity(
        context,
        reminderId.toInt(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    }

    // Status-bar icons must be monochrome: use the dedicated bell icon (shipped by the app module),
    // falling back to the system reminder icon instead of the colorful launcher icon.
    val smallIcon = context.resources
      .getIdentifier("ic_stat_reminder", "drawable", context.packageName)
      .takeIf { it != 0 }
      ?: android.R.drawable.ic_popup_reminder

    val body = buildString {
      if (categoryLabel.isNotBlank()) {
        append('[')
        append(categoryLabel)
        append("] ")
      }
      if (notes.isNotBlank()) {
        append(notes)
      } else {
        append("Student Suite")
      }
    }

    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(smallIcon)
      .setContentTitle(title)
      .setContentText(body)
      .setStyle(NotificationCompat.BigTextStyle().bigText(body))
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setAutoCancel(true)
      .apply {
        if (contentPendingIntent != null) {
          setContentIntent(contentPendingIntent)
        }
      }
      .build()

    return runCatching {
      NotificationManagerCompat.from(context).notify(
        (reminderId and 0x7FFFFFFFL).toInt().coerceAtLeast(1),
        notification,
      )
      true
    }.getOrDefault(false)
  }
}
