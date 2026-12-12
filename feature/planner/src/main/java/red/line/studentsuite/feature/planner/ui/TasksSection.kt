package red.line.studentsuite.feature.planner.ui

import android.content.Intent
import android.provider.OpenableColumns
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
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import red.line.studentsuite.core.common.model.AppLanguage
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.EmptyStatePanel
import red.line.studentsuite.core.designsystem.components.SectionHeader
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.LocalAppLanguage
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.feature.planner.domain.CourseItem
import red.line.studentsuite.feature.planner.domain.JalaliDateConverter
import red.line.studentsuite.feature.planner.domain.PlannerTaskItem
import red.line.studentsuite.feature.planner.domain.TaskPriority
import red.line.studentsuite.feature.planner.domain.TaskType

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasksSection(
  uiState: PlannerUiState,
  onSetFilter: (TaskFilter) -> Unit,
  onSetSortOrder: (TaskSortOrder) -> Unit,
  onSaveTask: (PlannerTaskItem) -> Unit,
  onToggleCompleted: (Long, Boolean) -> Unit,
  onDeleteTask: (Long) -> Unit,
) {
  val isFa = LocalAppLanguage.current == AppLanguage.PERSIAN
  var showDialog by remember { mutableStateOf(false) }
  var editingTask by remember { mutableStateOf<PlannerTaskItem?>(null) }

  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    SectionHeader(
      title = LocalizedText("تکالیف و پروژه‌ها", "Assignments & Projects"),
      subtitle = LocalizedText("اولویت‌بندی، موعد تحویل و پیوست فایل", "Priorities, due dates & SAF attachments"),
      trailing = {
        Button(
          onClick = {
            editingTask = null
            showDialog = true
          },
          modifier = Modifier.testTag("add_task_button"),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text(localized(LocalizedText("تکلیف جدید", "New Task")))
        }
      },
    )

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      TaskFilter.entries.forEach { filter ->
        FilterChip(
          selected = uiState.taskFilter == filter,
          onClick = { onSetFilter(filter) },
          label = { Text(localized(filter.label)) },
          modifier = Modifier.testTag("task_filter_${filter.name}"),
        )
      }
      TaskSortOrder.entries.forEach { sort ->
        FilterChip(
          selected = uiState.taskSortOrder == sort,
          onClick = { onSetSortOrder(sort) },
          label = { Text(localized(sort.label)) },
        )
      }
    }

    if (uiState.visibleTasks.isEmpty()) {
      EmptyStatePanel(
        icon = Icons.AutoMirrored.Rounded.Assignment,
        title = LocalizedText("تکلیفی وجود ندارد", "No Tasks Found"),
        description = LocalizedText(
          "تکلیف یا پروژه جدیدی ثبت کنید و فایل‌های مربوطه را پیوست نمایید.",
          "Create an assignment or project and optionally attach a local file.",
        ),
      )
    } else {
      uiState.visibleTasks.forEach { task ->
        val courseName = uiState.snapshot.courses.firstOrNull { it.id == task.courseId }?.name
        val jDate = JalaliDateConverter.millisToJalaliDate(task.dueDateMillis)
        val gDate = JalaliDateConverter.millisToLocalDate(task.dueDateMillis)
        val dateText = if (isFa) "${jDate.formatVerboseFa()} ($gDate)" else "$gDate (${jDate.formatNumeric()})"

        StudentSuiteCard(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("task_card_${task.id}"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Checkbox(
              checked = task.isCompleted,
              onCheckedChange = { checked -> onToggleCompleted(task.id, checked) },
              modifier = Modifier.testTag("task_checkbox_${task.id}"),
            )
            Spacer(Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = task.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
              )
              Spacer(Modifier.height(2.dp))
              Text(
                text = buildString {
                  append(localized(task.taskType.label))
                  if (!courseName.isNullOrBlank()) {
                    append(" • ")
                    append(courseName)
                  }
                  append(" • ")
                  append(dateText)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              if (task.description.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                  text = task.description,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Spacer(Modifier.height(4.dp))
              FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = when (task.priority) {
                    TaskPriority.HIGH -> MaterialTheme.colorScheme.errorContainer
                    TaskPriority.MEDIUM -> MaterialTheme.colorScheme.secondaryContainer
                    TaskPriority.LOW -> MaterialTheme.colorScheme.surfaceVariant
                  },
                ) {
                  Text(
                    text = localized(task.priority.label),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                  )
                }
                if (!task.attachmentName.isNullOrBlank()) {
                  Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(12.dp))
                      Spacer(Modifier.width(2.dp))
                      Text(task.attachmentName, style = MaterialTheme.typography.labelSmall)
                    }
                  }
                }
              }
            }
            IconButton(
              onClick = {
                editingTask = task
                showDialog = true
              },
            ) {
              Icon(Icons.Rounded.Edit, contentDescription = localized(LocalizedText("ویرایش", "Edit")))
            }
            IconButton(onClick = { onDeleteTask(task.id) }) {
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
    TaskEditorDialog(
      initial = editingTask,
      courses = uiState.snapshot.courses,
      onDismiss = { showDialog = false },
      onConfirm = { item ->
        onSaveTask(item)
        showDialog = false
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskEditorDialog(
  initial: PlannerTaskItem?,
  courses: List<CourseItem>,
  onDismiss: () -> Unit,
  onConfirm: (PlannerTaskItem) -> Unit,
) {
  val context = LocalContext.current
  val initialDate = initial?.let { JalaliDateConverter.millisToLocalDate(it.dueDateMillis) }
    ?: LocalDate.now().plusDays(3)
  val initialJalali = JalaliDateConverter.gregorianToJalali(initialDate)

  var title by remember { mutableStateOf(initial?.title ?: "") }
  var description by remember { mutableStateOf(initial?.description ?: "") }
  var selectedCourseId by remember { mutableStateOf(initial?.courseId) }
  var taskType by remember { mutableStateOf(initial?.taskType ?: TaskType.ASSIGNMENT) }
  var priority by remember { mutableStateOf(initial?.priority ?: TaskPriority.MEDIUM) }
  var jYear by remember { mutableStateOf(initialJalali.year.toString()) }
  var jMonth by remember { mutableStateOf(initialJalali.month.toString()) }
  var jDay by remember { mutableStateOf(initialJalali.day.toString()) }
  var attachmentUri by remember { mutableStateOf(initial?.attachmentUri) }
  var attachmentName by remember { mutableStateOf(initial?.attachmentName) }

  val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) {
      runCatching {
        context.contentResolver.takePersistableUriPermission(
          uri,
          Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
      }
      val displayName = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
          if (c.moveToFirst()) c.getString(0) else null
        }
      }.getOrNull() ?: uri.lastPathSegment ?: "attachment"
      attachmentUri = uri.toString()
      attachmentName = displayName
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        localized(
          if (initial == null) LocalizedText("افزودن تکلیف / پروژه", "Add Task / Project")
          else LocalizedText("ویرایش تکلیف", "Edit Task"),
        ),
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text(localized(LocalizedText("عنوان *", "Title *"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("task_title_input"),
        )
        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text(localized(LocalizedText("توضیحات", "Description"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedTextField(
            value = jYear,
            onValueChange = { jYear = it.filter { c -> c.isDigit() } },
            label = { Text(localized(LocalizedText("سال شمسی", "J Year"))) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = jMonth,
            onValueChange = { jMonth = it.filter { c -> c.isDigit() } },
            label = { Text(localized(LocalizedText("ماه", "Month"))) },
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
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          TaskType.entries.forEach { t ->
            FilterChip(
              selected = taskType == t,
              onClick = { taskType = t },
              label = { Text(localized(t.label)) },
            )
          }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          TaskPriority.entries.forEach { p ->
            FilterChip(
              selected = priority == p,
              onClick = { priority = p },
              label = { Text(localized(p.label)) },
            )
          }
        }
        if (courses.isNotEmpty()) {
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            courses.forEach { c ->
              FilterChip(
                selected = selectedCourseId == c.id,
                onClick = { selectedCourseId = if (selectedCourseId == c.id) null else c.id },
                label = { Text(c.name) },
              )
            }
          }
        }
        OutlinedButton(
          onClick = { filePicker.launch(arrayOf("*/*")) },
          modifier = Modifier.fillMaxWidth().testTag("attach_task_file_button"),
        ) {
          Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(
            attachmentName ?: localized(LocalizedText("پیوست فایل از دستگاه (SAF)", "Attach Local File (SAF)")),
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (title.isNotBlank()) {
            val jy = (jYear.toIntOrNull() ?: initialJalali.year).coerceIn(1, 3000)
            val jm = (jMonth.toIntOrNull() ?: initialJalali.month).coerceIn(1, 12)
            val maxD = JalaliDateConverter.jalaliMonthLength(jy, jm)
            val jd = (jDay.toIntOrNull() ?: initialJalali.day).coerceIn(1, maxD)
            val gDate = JalaliDateConverter.jalaliToGregorian(jy, jm, jd)
            val dueMillis = JalaliDateConverter.localDateAndMinutesToMillis(gDate, 23 * 60 + 59)
            onConfirm(
              PlannerTaskItem(
                id = initial?.id ?: 0L,
                courseId = selectedCourseId,
                title = title.trim(),
                dueDateMillis = dueMillis,
                isCompleted = initial?.isCompleted ?: false,
                priority = priority,
                description = description.trim(),
                attachmentUri = attachmentUri,
                attachmentName = attachmentName,
                taskType = taskType,
                createdAtMillis = initial?.createdAtMillis ?: System.currentTimeMillis(),
              ),
            )
          }
        },
        modifier = Modifier.testTag("confirm_task_button"),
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
