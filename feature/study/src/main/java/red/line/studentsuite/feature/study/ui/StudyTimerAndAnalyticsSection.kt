package red.line.studentsuite.feature.study.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.EmptyStatePanel
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.feature.study.domain.StudyCourseRef
import red.line.studentsuite.feature.study.domain.StudySessionItem

@Composable
fun StudyTimerAndAnalyticsSection(
  uiState: StudyUiState,
  onUpdateTimerConfig: (focusMin: Int?, breakMin: Int?, courseId: Long?, topic: String?, goal: String?, notes: String?) -> Unit,
  onSwitchTimerPhase: (TimerPhase) -> Unit,
  onToggleTimer: () -> Unit,
  onResetTimer: () -> Unit,
  onCompleteAndLogTimer: () -> Unit,
  onSaveSession: (StudySessionItem) -> Unit,
  onDeleteSession: (Long) -> Unit,
  onUpdateDailyGoal: (Int) -> Unit,
  onScheduleSessionReminder: (title: String, notes: String, triggerAtMillis: Long, sessionId: Long?) -> Unit,
) {
  var showGoalDialog by remember { mutableStateOf(false) }
  var showManualSessionDialog by remember { mutableStateOf(false) }
  var reminderTargetSession by remember { mutableStateOf<StudySessionItem?>(null) }

  val mins = uiState.timerRemainingSeconds / 60
  val secs = uiState.timerRemainingSeconds % 60
  val timerFormatted = "%02d:%02d".format(mins, secs)

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    // 1. Focus & Break Timer Card
    StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Rounded.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
              text = localized(LocalizedText("زمان‌سنج مطالعه و استراحت", "Focus & Break Timer")),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TimerPhase.entries.forEach { phase ->
              FilterChip(
                selected = uiState.timerPhase == phase,
                onClick = { onSwitchTimerPhase(phase) },
                label = { Text(localized(phase.label)) },
                modifier = Modifier.testTag("timer_phase_${phase.name}"),
              )
            }
          }
        }

        Surface(
          modifier = Modifier.fillMaxWidth(),
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
          shape = RoundedCornerShape(16.dp),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp, horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = timerFormatted,
              style = MaterialTheme.typography.displayMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.testTag("study_timer_display"),
            )
            Text(
              text = localized(
                LocalizedText(
                  "مدت تمرکز: ${uiState.focusDurationMinutes} د • استراحت: ${uiState.breakDurationMinutes} د",
                  "Focus: ${uiState.focusDurationMinutes}m • Break: ${uiState.breakDurationMinutes}m",
                ),
              ),
              style = MaterialTheme.typography.labelMedium,
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = onToggleTimer,
            modifier = Modifier.weight(1f).testTag("timer_toggle_button"),
          ) {
            Icon(
              imageVector = if (uiState.isTimerRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
              contentDescription = null,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              localized(
                if (uiState.isTimerRunning) LocalizedText("توقف", "Pause")
                else LocalizedText("شروع", "Start"),
              ),
            )
          }
          OutlinedButton(
            onClick = onResetTimer,
            modifier = Modifier.testTag("timer_reset_button"),
          ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null)
            Spacer(modifier = Modifier.width(4.dp))
            Text(localized(LocalizedText("بازنشانی", "Reset")))
          }
          FilledTonalButton(
            onClick = onCompleteAndLogTimer,
            modifier = Modifier.testTag("timer_log_session_button"),
          ) {
            Icon(Icons.Rounded.Check, contentDescription = null)
            Spacer(modifier = Modifier.width(4.dp))
            Text(localized(LocalizedText("ثبت جلسه", "Log")))
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = { onUpdateTimerConfig((uiState.focusDurationMinutes + 5).coerceAtMost(120), null, uiState.activeSessionCourseId, null, null, null) },
            modifier = Modifier.weight(1f),
          ) {
            Text(localized(LocalizedText("+۵ دقیقه مطالعه", "+5m Focus")))
          }
          OutlinedButton(
            onClick = { onUpdateTimerConfig((uiState.focusDurationMinutes - 5).coerceAtLeast(5), null, uiState.activeSessionCourseId, null, null, null) },
            modifier = Modifier.weight(1f),
          ) {
            Text(localized(LocalizedText("-۵ دقیقه مطالعه", "-5m Focus")))
          }
        }

        if (uiState.snapshot.courses.isNotEmpty()) {
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            FilterChip(
              selected = uiState.activeSessionCourseId == null,
              onClick = { onUpdateTimerConfig(null, null, null, null, null, null) },
              label = { Text(localized(LocalizedText("مطالعه آزاد", "General"))) },
            )
            uiState.snapshot.courses.forEach { course ->
              FilterChip(
                selected = uiState.activeSessionCourseId == course.id,
                onClick = { onUpdateTimerConfig(null, null, course.id, null, null, null) },
                label = { Text(course.name) },
              )
            }
          }
        }

        OutlinedTextField(
          value = uiState.activeSessionTopic,
          onValueChange = { onUpdateTimerConfig(null, null, uiState.activeSessionCourseId, it, null, null) },
          label = { Text(localized(LocalizedText("مبحث جلسه فعلی", "Current Topic"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("timer_topic_input"),
        )
        OutlinedTextField(
          value = uiState.activeSessionNotes,
          onValueChange = { onUpdateTimerConfig(null, null, uiState.activeSessionCourseId, null, null, it) },
          label = { Text(localized(LocalizedText("یادداشت کوتاه جلسه", "Quick Session Note"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }

    // 2. Daily Goal & Analytics Summary
    StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text(
              text = localized(LocalizedText("هدف مطالعه روزانه", "Daily Study Goal")),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = localized(
                LocalizedText(
                  "امروز: ${uiState.analytics.todayMinutes} از ${uiState.analytics.dailyGoalMinutes} دقیقه",
                  "Today: ${uiState.analytics.todayMinutes} / ${uiState.analytics.dailyGoalMinutes} min",
                ),
              ),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.testTag("daily_goal_progress_text"),
            )
          }
          IconButton(
            onClick = { showGoalDialog = true },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("edit_daily_goal_button"),
          ) {
            Icon(Icons.Rounded.Edit, contentDescription = localized(LocalizedText("تغییر هدف روزانه", "Edit Daily Goal")))
          }
        }
        LinearProgressIndicator(
          progress = { uiState.analytics.dailyGoalProgress },
          modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = localized(LocalizedText("مجموع هفته: ${uiState.analytics.weeklyTotalMinutes} د", "Weekly: ${uiState.analytics.weeklyTotalMinutes}m")),
            style = MaterialTheme.typography.labelMedium,
          )
          Text(
            text = localized(LocalizedText("جلسات ثبت‌شده: ${uiState.analytics.completedSessionsCount}", "Sessions: ${uiState.analytics.completedSessionsCount}")),
            style = MaterialTheme.typography.labelMedium,
          )
        }
      }
    }

    // 3. Weekly Bar Chart Card
    StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = localized(LocalizedText("نمودار مطالعه ۷ روز گذشته", "7-Day Study Chart")),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        val series = uiState.analytics.weeklySeries
        val maxVal = (series.maxOfOrNull { it.minutes } ?: 0).coerceAtLeast(30)
        val barColor = MaterialTheme.colorScheme.primary
        val trackColor = MaterialTheme.colorScheme.surfaceVariant
        Canvas(
          modifier = Modifier
            .fillMaxWidth()
            .height(110.dp)
            .testTag("weekly_study_chart"),
        ) {
          if (series.isNotEmpty()) {
            val slotW = size.width / series.size
            val barW = slotW * 0.5f
            series.forEachIndexed { idx, pt ->
              val left = idx * slotW + (slotW - barW) / 2f
              drawRoundRect(
                color = trackColor,
                topLeft = Offset(left, 0f),
                size = Size(barW, size.height),
                cornerRadius = CornerRadius(10f, 10f),
              )
              val ratio = (pt.minutes.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
              val barH = size.height * ratio
              if (barH > 0f) {
                drawRoundRect(
                  color = barColor,
                  topLeft = Offset(left, size.height - barH),
                  size = Size(barW, barH),
                  cornerRadius = CornerRadius(10f, 10f),
                )
              }
            }
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceAround,
        ) {
          series.forEach { pt ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text("${pt.minutes}د", style = MaterialTheme.typography.labelSmall)
              Text(localized(pt.dayLabel), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
        }
      }
    }

    // 4. Per-course progress breakdown
    if (uiState.analytics.courseBreakdown.isNotEmpty()) {
      StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = localized(LocalizedText("پیشرفت مطالعه به تفکیک درس", "Course Study Breakdown")),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          uiState.analytics.courseBreakdown.forEach { item ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(localized(item.courseName), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Text(
                  text = localized(LocalizedText("${item.totalMinutes} دقیقه (${(item.shareFraction * 100).toInt()}%)", "${item.totalMinutes}m (${(item.shareFraction * 100).toInt()}%)")),
                  style = MaterialTheme.typography.labelSmall,
                )
              }
              LinearProgressIndicator(
                progress = { item.shareFraction },
                color = Color(item.colorHex),
                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
              )
            }
          }
        }
      }
    }

    // 5. Planned & Logged Sessions
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = localized(LocalizedText("جلسات مطالعه و یادآورها", "Study Sessions & Log")),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
      FilledTonalButton(
        onClick = { showManualSessionDialog = true },
        modifier = Modifier.testTag("add_study_session_button"),
      ) {
        Icon(Icons.Rounded.Add, contentDescription = null)
        Spacer(modifier = Modifier.width(4.dp))
        Text(localized(LocalizedText("ثبت / برنامه‌ریزی", "Log / Plan")))
      }
    }

    if (uiState.snapshot.studySessions.isEmpty()) {
      EmptyStatePanel(
        icon = Icons.Rounded.Timer,
        title = LocalizedText("هنوز جلسه‌ای ثبت نشده است", "No Study Sessions Yet"),
        description = LocalizedText(
          "با تایمر بالا مطالعه کنید یا به‌صورت دستی جلسه ثبت و یادآور تنظیم کنید.",
          "Use the focus timer above or log/plan a session with an offline reminder.",
        ),
      )
    } else {
      uiState.snapshot.studySessions.forEach { session ->
        val courseName = uiState.snapshot.courses.firstOrNull { it.id == session.courseId }?.name
        StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
          ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Text(session.topic, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
              Text(
                text = localized(
                  LocalizedText(
                    "${courseName ?: "مطالعه آزاد"} • ${session.actualMinutes} از ${session.plannedMinutes} دقیقه",
                    "${courseName ?: "General"} • ${session.actualMinutes}/${session.plannedMinutes} min",
                  ),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              if (session.goal.isNotBlank()) {
                Text(
                  text = localized(LocalizedText("هدف: ${session.goal}", "Goal: ${session.goal}")),
                  style = MaterialTheme.typography.labelSmall,
                )
              }
              if (session.notes.isNotBlank()) {
                Text(
                  text = session.notes,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Row {
              IconButton(
                onClick = { reminderTargetSession = session },
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(
                  imageVector = Icons.Rounded.NotificationsActive,
                  contentDescription = localized(LocalizedText("تنظیم یادآور جلسه", "Schedule Reminder")),
                )
              }
              IconButton(
                onClick = { onDeleteSession(session.id) },
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(Icons.Rounded.Delete, contentDescription = localized(LocalizedText("حذف", "Delete")))
              }
            }
          }
        }
      }
    }
  }

  if (showGoalDialog) {
    var goalText by remember { mutableStateOf(uiState.analytics.dailyGoalMinutes.toString()) }
    AlertDialog(
      onDismissRequest = { showGoalDialog = false },
      title = { Text(localized(LocalizedText("تنظیم هدف روزانه (دقیقه)", "Set Daily Study Goal (min)"))) },
      text = {
        OutlinedTextField(
          value = goalText,
          onValueChange = { goalText = it.filter(Char::isDigit) },
          label = { Text(localized(LocalizedText("دقیقه در روز (۱۵ تا ۷۲۰)", "Minutes/day (15–720)"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("daily_goal_input"),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            val minsGoal = goalText.toIntOrNull()?.coerceIn(15, 720) ?: 120
            onUpdateDailyGoal(minsGoal)
            showGoalDialog = false
          },
          modifier = Modifier.testTag("save_daily_goal_button"),
        ) {
          Text(localized(LocalizedText("ذخیره", "Save")))
        }
      },
      dismissButton = {
        TextButton(onClick = { showGoalDialog = false }) {
          Text(localized(LocalizedText("انصراف", "Cancel")))
        }
      },
    )
  }

  if (showManualSessionDialog) {
    ManualSessionDialog(
      courses = uiState.snapshot.courses,
      onDismiss = { showManualSessionDialog = false },
      onSave = { session ->
        onSaveSession(session)
        showManualSessionDialog = false
      },
    )
  }

  val remSession = reminderTargetSession
  if (remSession != null) {
    var delayHours by remember { mutableStateOf("1") }
    AlertDialog(
      onDismissRequest = { reminderTargetSession = null },
      title = { Text(localized(LocalizedText("یادآور جلسه مطالعه", "Study Session Reminder"))) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = localized(
              LocalizedText(
                "یادآور با استفاده از سیستم زمان‌بندی آفلاین دستگاه ثبت می‌شود.",
                "Scheduled cleanly via the app's offline reminder engine.",
              ),
            ),
            style = MaterialTheme.typography.bodySmall,
          )
          OutlinedTextField(
            value = delayHours,
            onValueChange = { delayHours = it.filter(Char::isDigit) },
            label = { Text(localized(LocalizedText("چند ساعت دیگر؟", "Hours from now"))) },
            singleLine = true,
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val hrs = (delayHours.toLongOrNull() ?: 1L).coerceIn(1L, 168L)
            onScheduleSessionReminder(
              remSession.topic,
              remSession.goal.ifBlank { remSession.notes },
              System.currentTimeMillis() + hrs * 3_600_000L,
              remSession.id,
            )
            reminderTargetSession = null
          },
        ) {
          Text(localized(LocalizedText("ثبت یادآور", "Schedule")))
        }
      },
      dismissButton = {
        TextButton(onClick = { reminderTargetSession = null }) {
          Text(localized(LocalizedText("بستن", "Close")))
        }
      },
    )
  }
}

@Composable
private fun ManualSessionDialog(
  courses: List<StudyCourseRef>,
  onDismiss: () -> Unit,
  onSave: (StudySessionItem) -> Unit,
) {
  var topic by remember { mutableStateOf("") }
  var goal by remember { mutableStateOf("") }
  var notes by remember { mutableStateOf("") }
  var plannedText by remember { mutableStateOf("45") }
  var actualText by remember { mutableStateOf("45") }
  var selectedCourseId by remember { mutableStateOf<Long?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(localized(LocalizedText("ثبت جلسه مطالعه", "Log Study Session"))) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = topic,
          onValueChange = { topic = it },
          label = { Text(localized(LocalizedText("مبحث مطالعه", "Topic"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("session_topic_input"),
        )
        if (courses.isNotEmpty()) {
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            FilterChip(
              selected = selectedCourseId == null,
              onClick = { selectedCourseId = null },
              label = { Text(localized(LocalizedText("آزاد", "General"))) },
            )
            courses.forEach { c ->
              FilterChip(
                selected = selectedCourseId == c.id,
                onClick = { selectedCourseId = c.id },
                label = { Text(c.name) },
              )
            }
          }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = plannedText,
            onValueChange = { plannedText = it.filter(Char::isDigit) },
            label = { Text(localized(LocalizedText("برنامه‌ریزی (د)", "Planned (m)"))) },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = actualText,
            onValueChange = { actualText = it.filter(Char::isDigit) },
            label = { Text(localized(LocalizedText("انجام‌شده (د)", "Actual (m)"))) },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        OutlinedTextField(
          value = goal,
          onValueChange = { goal = it },
          label = { Text(localized(LocalizedText("هدف (اختیاری)", "Goal"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it },
          label = { Text(localized(LocalizedText("یادداشت کوتاه", "Notes"))) },
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (topic.isNotBlank()) {
            val now = System.currentTimeMillis()
            val actual = (actualText.toIntOrNull() ?: 0).coerceIn(0, 600)
            val planned = (plannedText.toIntOrNull() ?: 25).coerceIn(1, 600)
            onSave(
              StudySessionItem(
                courseId = selectedCourseId,
                topic = topic.trim(),
                goal = goal.trim(),
                plannedMinutes = planned,
                actualMinutes = actual,
                notes = notes.trim(),
                isCompleted = actual > 0,
                startedAtMillis = now - actual * 60_000L,
                completedAtMillis = if (actual > 0) now else null,
              ),
            )
          }
        },
        modifier = Modifier.testTag("save_study_session_confirm_button"),
      ) {
        Text(localized(LocalizedText("ثبت", "Save")))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(localized(LocalizedText("انصراف", "Cancel")))
      }
    },
  )
}
