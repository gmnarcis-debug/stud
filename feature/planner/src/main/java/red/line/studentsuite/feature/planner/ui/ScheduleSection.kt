package red.line.studentsuite.feature.planner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.EmptyStatePanel
import red.line.studentsuite.core.designsystem.components.SectionHeader
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.LocalAppLanguage
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.core.common.model.AppLanguage
import red.line.studentsuite.feature.planner.domain.ClassScheduleItem
import red.line.studentsuite.feature.planner.domain.CourseItem
import red.line.studentsuite.feature.planner.domain.JalaliDateConverter
import red.line.studentsuite.feature.planner.domain.ScheduleConflict

@Composable
fun ScheduleSection(
  uiState: PlannerUiState,
  onSelectDay: (Int) -> Unit,
  onToggleFullWeek: (Boolean) -> Unit,
  onPreviewConflicts: (ClassScheduleItem) -> List<ScheduleConflict>,
  onSaveSchedule: (ClassScheduleItem) -> Unit,
  onDeleteSchedule: (Long) -> Unit,
) {
  val isFa = LocalAppLanguage.current == AppLanguage.PERSIAN
  var showDialog by remember { mutableStateOf(false) }
  var editingSchedule by remember { mutableStateOf<ClassScheduleItem?>(null) }

  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    SectionHeader(
      title = LocalizedText("برنامه کلاسی هفتگی", "Weekly Class Schedule"),
      subtitle = LocalizedText("نمای روزانه/هفتگی و تشخیص تداخل زمانی", "Daily/weekly view with conflict check"),
      trailing = {
        Button(
          onClick = {
            editingSchedule = null
            showDialog = true
          },
          modifier = Modifier.testTag("add_schedule_button"),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text(localized(LocalizedText("کلاس جدید", "Add Class")))
        }
      },
    )

    if (uiState.scheduleConflicts.isNotEmpty()) {
      StudentSuiteCard(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("schedule_conflict_banner"),
        containerColor = MaterialTheme.colorScheme.errorContainer,
        borderColor = MaterialTheme.colorScheme.error,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
          Text(
            text = localized(
              LocalizedText(
                "هشدار: ${uiState.scheduleConflicts.size} کلاس در برنامه هفتگی تداخل زمانی دارند!",
                "Warning: ${uiState.scheduleConflicts.size} scheduled classes have time conflicts!",
              ),
            ),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onErrorContainer,
          )
        }
      }
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FilterChip(
        selected = uiState.showFullWeekSchedule,
        onClick = { onToggleFullWeek(true) },
        label = { Text(localized(LocalizedText("کل هفته", "Full Week"))) },
        modifier = Modifier.testTag("schedule_full_week_chip"),
      )
      (0..6).forEach { day ->
        val dayName = if (isFa) JalaliDateConverter.weekdayNameFa(day) else JalaliDateConverter.weekdayNameEn(day)
        FilterChip(
          selected = !uiState.showFullWeekSchedule && uiState.selectedDayOfWeek == day,
          onClick = { onSelectDay(day) },
          label = { Text(dayName) },
          modifier = Modifier.testTag("schedule_day_chip_$day"),
        )
      }
    }

    val visibleSchedules = if (uiState.showFullWeekSchedule) {
      uiState.snapshot.schedules
    } else {
      uiState.snapshot.schedules.filter { it.dayOfWeek == uiState.selectedDayOfWeek }
    }

    if (visibleSchedules.isEmpty()) {
      EmptyStatePanel(
        icon = Icons.Rounded.Schedule,
        title = LocalizedText("کلاسی ثبت نشده است", "No Classes Scheduled"),
        description = LocalizedText(
          "کلاس‌های ترم خود را با ساعت و مکان ثبت کنید.",
          "Add class sessions with time and room details.",
        ),
      )
    } else {
      val grouped = visibleSchedules.groupBy { it.dayOfWeek }.toSortedMap()
      grouped.forEach { (dayIndex, items) ->
        val dayTitle = if (isFa) JalaliDateConverter.weekdayNameFa(dayIndex) else JalaliDateConverter.weekdayNameEn(dayIndex)
        Text(
          text = dayTitle,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary,
        )
        items.forEach { item ->
          val hasConflict = uiState.scheduleConflicts.containsKey(item.id)
          StudentSuiteCard(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("schedule_card_${item.id}"),
            borderColor = if (hasConflict) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier = Modifier
                  .size(10.dp, 46.dp)
                  .clip(RoundedCornerShape(5.dp))
                  .background(Color(item.colorHex)),
              )
              Spacer(Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = item.courseName,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                  text = "${JalaliDateConverter.formatMinutes(item.startMinutes)} - ${JalaliDateConverter.formatMinutes(item.endMinutes)}" +
                    if (item.location.isNotBlank()) " • ${item.location}" else "",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (item.instructor.isNotBlank()) {
                  Text(
                    text = item.instructor,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                if (hasConflict) {
                  Spacer(Modifier.height(4.dp))
                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                  ) {
                    Text(
                      text = localized(LocalizedText("تداخل زمانی دارد", "Time Conflict")),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.error,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                  }
                }
              }
              IconButton(
                onClick = {
                  editingSchedule = item
                  showDialog = true
                },
              ) {
                Icon(Icons.Rounded.Edit, contentDescription = localized(LocalizedText("ویرایش", "Edit")))
              }
              IconButton(onClick = { onDeleteSchedule(item.id) }) {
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
  }

  if (showDialog) {
    ScheduleEditorDialog(
      initial = editingSchedule,
      courses = uiState.snapshot.courses,
      defaultDay = uiState.selectedDayOfWeek,
      onPreviewConflicts = onPreviewConflicts,
      onDismiss = { showDialog = false },
      onConfirm = { item ->
        onSaveSchedule(item)
        showDialog = false
      },
    )
  }
}

@Composable
private fun ScheduleEditorDialog(
  initial: ClassScheduleItem?,
  courses: List<CourseItem>,
  defaultDay: Int,
  onPreviewConflicts: (ClassScheduleItem) -> List<ScheduleConflict>,
  onDismiss: () -> Unit,
  onConfirm: (ClassScheduleItem) -> Unit,
) {
  val isFa = LocalAppLanguage.current == AppLanguage.PERSIAN
  var selectedCourseId by remember { mutableStateOf(initial?.courseId) }
  var courseName by remember { mutableStateOf(initial?.courseName ?: "") }
  var instructor by remember { mutableStateOf(initial?.instructor ?: "") }
  var location by remember { mutableStateOf(initial?.location ?: "") }
  var dayOfWeek by remember { mutableIntStateOf(initial?.dayOfWeek ?: defaultDay) }
  var startHour by remember { mutableStateOf(((initial?.startMinutes ?: (8 * 60)) / 60).toString()) }
  var startMin by remember { mutableStateOf(((initial?.startMinutes ?: 0) % 60).toString()) }
  var endHour by remember { mutableStateOf(((initial?.endMinutes ?: (9 * 60 + 30)) / 60).toString()) }
  var endMin by remember { mutableStateOf(((initial?.endMinutes ?: (9 * 60 + 30)) % 60).toString()) }

  val startTotal = ((startHour.toIntOrNull() ?: 8).coerceIn(0, 23)) * 60 + ((startMin.toIntOrNull() ?: 0).coerceIn(0, 59))
  val endTotal = ((endHour.toIntOrNull() ?: 9).coerceIn(0, 23)) * 60 + ((endMin.toIntOrNull() ?: 30).coerceIn(0, 59))

  val candidate = ClassScheduleItem(
    id = initial?.id ?: 0L,
    courseId = selectedCourseId,
    courseName = courseName.ifBlank { "Class" },
    instructor = instructor,
    location = location,
    dayOfWeek = dayOfWeek,
    startMinutes = startTotal,
    endMinutes = endTotal,
  )
  val conflicts = onPreviewConflicts(candidate)

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        localized(
          if (initial == null) LocalizedText("افزودن جلسه کلاس", "Add Class Session")
          else LocalizedText("ویرایش جلسه کلاس", "Edit Class Session"),
        ),
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (courses.isNotEmpty()) {
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            courses.forEach { c ->
              FilterChip(
                selected = selectedCourseId == c.id,
                onClick = {
                  selectedCourseId = c.id
                  courseName = c.name
                  if (instructor.isBlank()) instructor = c.instructor
                },
                label = { Text(c.name) },
              )
            }
          }
        }
        OutlinedTextField(
          value = courseName,
          onValueChange = { courseName = it },
          label = { Text(localized(LocalizedText("نام درس *", "Course Name *"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("schedule_course_input"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = instructor,
            onValueChange = { instructor = it },
            label = { Text(localized(LocalizedText("استاد", "Instructor"))) },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = location,
            onValueChange = { location = it },
            label = { Text(localized(LocalizedText("کلاس/ساختمان", "Room"))) },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          (0..6).forEach { d ->
            val label = if (isFa) JalaliDateConverter.weekdayNameFa(d) else JalaliDateConverter.weekdayNameEn(d)
            FilterChip(
              selected = dayOfWeek == d,
              onClick = { dayOfWeek = d },
              label = { Text(label) },
            )
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedTextField(
            value = startHour,
            onValueChange = { startHour = it.filter { c -> c.isDigit() } },
            label = { Text(localized(LocalizedText("شروع(ساعت)", "Start H"))) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = startMin,
            onValueChange = { startMin = it.filter { c -> c.isDigit() } },
            label = { Text(localized(LocalizedText("دقیقه", "Min"))) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = endHour,
            onValueChange = { endHour = it.filter { c -> c.isDigit() } },
            label = { Text(localized(LocalizedText("پایان(ساعت)", "End H"))) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = endMin,
            onValueChange = { endMin = it.filter { c -> c.isDigit() } },
            label = { Text(localized(LocalizedText("دقیقه", "Min"))) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
        }
        if (endTotal <= startTotal) {
          Text(
            text = localized(LocalizedText("ساعت پایان باید بعد از ساعت شروع باشد.", "End time must be after start time.")),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
        if (conflicts.isNotEmpty()) {
          Text(
            text = localized(
              LocalizedText(
                "تداخل با: ${conflicts.joinToString { it.existingSchedule.courseName }}",
                "Conflicts with: ${conflicts.joinToString { it.existingSchedule.courseName }}",
              ),
            ),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (courseName.isNotBlank() && endTotal > startTotal) {
            val matchedColor = courses.firstOrNull { it.id == selectedCourseId }?.colorHex
              ?: initial?.colorHex
              ?: PlannerCourseColors.first()
            onConfirm(candidate.copy(courseName = courseName.trim(), colorHex = matchedColor))
          }
        },
        modifier = Modifier.testTag("confirm_schedule_button"),
      ) {
        Text(localized(LocalizedText("ذخیره", "Save")))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(localized(LocalizedText("انصراف", "Cancel")))
      }
    },
  )
}
