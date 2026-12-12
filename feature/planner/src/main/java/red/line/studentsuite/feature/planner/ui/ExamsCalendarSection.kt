package red.line.studentsuite.feature.planner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import red.line.studentsuite.core.common.model.AppLanguage
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.EmptyStatePanel
import red.line.studentsuite.core.designsystem.components.SectionHeader
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.LocalAppLanguage
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.feature.planner.domain.CalendarDisplayMode
import red.line.studentsuite.feature.planner.domain.CourseItem
import red.line.studentsuite.feature.planner.domain.ExamItem
import red.line.studentsuite.feature.planner.domain.JalaliDateConverter

@Composable
fun ExamsCalendarSection(
  uiState: PlannerUiState,
  onSetCalendarMode: (CalendarDisplayMode) -> Unit,
  onNavigateMonth: (Int) -> Unit,
  onSelectDate: (LocalDate) -> Unit,
  onSaveExam: (ExamItem) -> Unit,
  onDeleteExam: (Long) -> Unit,
) {
  val isFa = LocalAppLanguage.current == AppLanguage.PERSIAN
  var showDialog by remember { mutableStateOf(false) }
  var editingExam by remember { mutableStateOf<ExamItem?>(null) }

  val examDates = remember(uiState.snapshot.exams) {
    uiState.snapshot.exams.map { JalaliDateConverter.millisToLocalDate(it.examDateMillis) }.toSet()
  }

  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    SectionHeader(
      title = LocalizedText("تقویم امتحانات", "Exam Calendar"),
      subtitle = LocalizedText("تقویم شمسی و میلادی با شمارش معکوس", "Dual Jalali/Gregorian calendar & countdown"),
      trailing = {
        Button(
          onClick = {
            editingExam = null
            showDialog = true
          },
          modifier = Modifier.testTag("add_exam_button"),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text(localized(LocalizedText("امتحان جدید", "Add Exam")))
        }
      },
    )

    StudentSuiteCard(modifier = Modifier.fillMaxWidth().testTag("exam_calendar_card")) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = uiState.calendarMode == CalendarDisplayMode.JALALI,
            onClick = { onSetCalendarMode(CalendarDisplayMode.JALALI) },
            label = { Text(localized(LocalizedText("شمسی", "Jalali"))) },
            modifier = Modifier.testTag("calendar_mode_jalali"),
          )
          FilterChip(
            selected = uiState.calendarMode == CalendarDisplayMode.GREGORIAN,
            onClick = { onSetCalendarMode(CalendarDisplayMode.GREGORIAN) },
            label = { Text(localized(LocalizedText("میلادی", "Gregorian"))) },
            modifier = Modifier.testTag("calendar_mode_gregorian"),
          )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = { onNavigateMonth(-1) },
            modifier = Modifier.testTag("calendar_prev_month"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = localized(LocalizedText("ماه قبل", "Previous Month")))
          }
          IconButton(
            onClick = { onNavigateMonth(1) },
            modifier = Modifier.testTag("calendar_next_month"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = localized(LocalizedText("ماه بعد", "Next Month")))
          }
        }
      }

      val monthHeader = if (uiState.calendarMode == CalendarDisplayMode.JALALI) {
        val mName = if (isFa) {
          JalaliDateConverter.jalaliMonthNameFa(uiState.calendarJalaliMonth)
        } else {
          JalaliDateConverter.jalaliMonthNameEn(uiState.calendarJalaliMonth)
        }
        "$mName ${uiState.calendarJalaliYear}"
      } else {
        val mName = if (isFa) {
          JalaliDateConverter.gregorianMonthNameFa(uiState.calendarGregorianMonth)
        } else {
          JalaliDateConverter.gregorianMonthNameEn(uiState.calendarGregorianMonth)
        }
        "$mName ${uiState.calendarGregorianYear}"
      }
      Text(
        text = monthHeader,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(vertical = 6.dp).testTag("calendar_month_title"),
      )

      val headers = if (isFa) {
        JalaliDateConverter.weekdayShortFaList()
      } else {
        JalaliDateConverter.weekdayShortEnList()
      }
      Row(modifier = Modifier.fillMaxWidth()) {
        headers.forEach { h ->
          Text(
            text = h,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Spacer(Modifier.height(6.dp))

      val rows = uiState.calendarCells.chunked(7)
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.forEach { week ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            week.forEach { cell ->
              val isSelected = cell.gregorianDate == uiState.selectedCalendarDate
              val hasExam = cell.gregorianDate in examDates
              val dayNum = if (uiState.calendarMode == CalendarDisplayMode.JALALI) {
                cell.jalaliDate.day
              } else {
                cell.gregorianDate.dayOfMonth
              }
              Box(
                modifier = Modifier
                  .weight(1f)
                  .aspectRatio(1f)
                  .clip(RoundedCornerShape(10.dp))
                  .background(
                    when {
                      isSelected -> MaterialTheme.colorScheme.primary
                      cell.isToday -> MaterialTheme.colorScheme.primaryContainer
                      else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (cell.inCurrentMonth) 0.4f else 0.15f)
                    },
                  )
                  .border(
                    width = if (cell.isToday && !isSelected) 1.dp else 0.dp,
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(10.dp),
                  )
                  .clickable { onSelectDate(cell.gregorianDate) },
                contentAlignment = Alignment.Center,
              ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  Text(
                    text = dayNum.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSelected || cell.isToday) FontWeight.Bold else FontWeight.Normal,
                    color = when {
                      isSelected -> MaterialTheme.colorScheme.onPrimary
                      cell.inCurrentMonth -> MaterialTheme.colorScheme.onSurface
                      else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    },
                  )
                  if (hasExam) {
                    Spacer(Modifier.height(2.dp))
                    Box(
                      modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(
                          if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.error,
                        ),
                    )
                  }
                }
              }
            }
          }
        }
      }

      Spacer(Modifier.height(8.dp))
      val selectedJ = JalaliDateConverter.gregorianToJalali(uiState.selectedCalendarDate)
      Text(
        text = localized(
          LocalizedText(
            "تاریخ انتخابی: ${selectedJ.formatVerboseFa()} (${uiState.selectedCalendarDate})",
            "Selected: ${uiState.selectedCalendarDate} (${selectedJ.formatNumeric()})",
          ),
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Medium,
      )
    }

    SectionHeader(
      title = LocalizedText("لیست امتحانات (${uiState.snapshot.exams.size})", "Upcoming Exams (${uiState.snapshot.exams.size})"),
    )

    if (uiState.snapshot.exams.isEmpty()) {
      EmptyStatePanel(
        icon = Icons.Rounded.Event,
        title = LocalizedText("امتحانی ثبت نشده است", "No Exams Recorded"),
        description = LocalizedText(
          "تاریخ و ساعت امتحانات پایان‌ترم را ثبت کنید تا شمارش معکوس فعال شود.",
          "Add exams to view calendar highlights and countdowns.",
        ),
      )
    } else {
      uiState.snapshot.exams.forEach { exam ->
        val daysLeft = JalaliDateConverter.daysUntil(exam.examDateMillis)
        val countdownLabel = when {
          daysLeft < 0 -> LocalizedText("برگزار شده", "Passed")
          daysLeft == 0L -> LocalizedText("امروز!", "Today!")
          daysLeft == 1L -> LocalizedText("فردا", "Tomorrow")
          else -> LocalizedText("$daysLeft روز مانده", "$daysLeft days left")
        }
        val jDate = JalaliDateConverter.millisToJalaliDate(exam.examDateMillis)
        val gDate = JalaliDateConverter.millisToLocalDate(exam.examDateMillis)
        val dateText = if (isFa) "${jDate.formatVerboseFa()} ($gDate)" else "$gDate (${jDate.formatNumeric()})"

        StudentSuiteCard(modifier = Modifier.fillMaxWidth().testTag("exam_card_${exam.id}")) {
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
                  text = exam.courseName,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                )
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = when {
                    daysLeft in 0..3 -> MaterialTheme.colorScheme.errorContainer
                    daysLeft > 3 -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                  },
                ) {
                  Text(
                    text = localized(countdownLabel),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                  )
                }
              }
              Spacer(Modifier.height(4.dp))
              Text(
                text = "$dateText • ${JalaliDateConverter.formatMinutes(exam.startMinutes)}" +
                  if (exam.location.isNotBlank()) " • ${exam.location}" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              if (exam.description.isNotBlank()) {
                Text(
                  text = exam.description,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            IconButton(
              onClick = {
                editingExam = exam
                showDialog = true
              },
            ) {
              Icon(Icons.Rounded.Edit, contentDescription = localized(LocalizedText("ویرایش", "Edit")))
            }
            IconButton(onClick = { onDeleteExam(exam.id) }) {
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
    ExamEditorDialog(
      initial = editingExam,
      defaultDate = uiState.selectedCalendarDate,
      courses = uiState.snapshot.courses,
      onDismiss = { showDialog = false },
      onConfirm = { exam ->
        onSaveExam(exam)
        showDialog = false
      },
    )
  }
}

@Composable
private fun ExamEditorDialog(
  initial: ExamItem?,
  defaultDate: LocalDate,
  courses: List<CourseItem>,
  onDismiss: () -> Unit,
  onConfirm: (ExamItem) -> Unit,
) {
  val initialLocalDate = initial?.let { JalaliDateConverter.millisToLocalDate(it.examDateMillis) } ?: defaultDate
  val initialJalali = JalaliDateConverter.gregorianToJalali(initialLocalDate)

  var selectedCourseId by remember { mutableStateOf(initial?.courseId) }
  var courseName by remember { mutableStateOf(initial?.courseName ?: "") }
  var location by remember { mutableStateOf(initial?.location ?: "") }
  var description by remember { mutableStateOf(initial?.description ?: "") }
  var jYear by remember { mutableStateOf(initialJalali.year.toString()) }
  var jMonth by remember { mutableStateOf(initialJalali.month.toString()) }
  var jDay by remember { mutableStateOf(initialJalali.day.toString()) }
  var startHour by remember { mutableStateOf(((initial?.startMinutes ?: (9 * 60)) / 60).toString()) }
  var startMin by remember { mutableStateOf(((initial?.startMinutes ?: 0) % 60).toString()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        localized(
          if (initial == null) LocalizedText("ثبت امتحان", "Add Exam")
          else LocalizedText("ویرایش امتحان", "Edit Exam"),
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
          modifier = Modifier.fillMaxWidth().testTag("exam_course_input"),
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
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedTextField(
            value = startHour,
            onValueChange = { startHour = it.filter { c -> c.isDigit() } },
            label = { Text(localized(LocalizedText("ساعت", "Hour"))) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(0.7f),
          )
          OutlinedTextField(
            value = startMin,
            onValueChange = { startMin = it.filter { c -> c.isDigit() } },
            label = { Text(localized(LocalizedText("دقیقه", "Min"))) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(0.7f),
          )
          OutlinedTextField(
            value = location,
            onValueChange = { location = it },
            label = { Text(localized(LocalizedText("مکان/سالن", "Hall"))) },
            singleLine = true,
            modifier = Modifier.weight(1.3f),
          )
        }
        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text(localized(LocalizedText("توضیحات / منابع امتحان", "Syllabus / Notes"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (courseName.isNotBlank()) {
            val jy = (jYear.toIntOrNull() ?: initialJalali.year).coerceIn(1, 3000)
            val jm = (jMonth.toIntOrNull() ?: initialJalali.month).coerceIn(1, 12)
            val maxD = JalaliDateConverter.jalaliMonthLength(jy, jm)
            val jd = (jDay.toIntOrNull() ?: initialJalali.day).coerceIn(1, maxD)
            val gDate = JalaliDateConverter.jalaliToGregorian(jy, jm, jd)
            val minutes = ((startHour.toIntOrNull() ?: 9).coerceIn(0, 23)) * 60 +
              ((startMin.toIntOrNull() ?: 0).coerceIn(0, 59))
            val millis = JalaliDateConverter.localDateAndMinutesToMillis(gDate, minutes)
            onConfirm(
              ExamItem(
                id = initial?.id ?: 0L,
                courseId = selectedCourseId,
                courseName = courseName.trim(),
                examDateMillis = millis,
                startMinutes = minutes,
                location = location.trim(),
                description = description.trim(),
                createdAtMillis = initial?.createdAtMillis ?: System.currentTimeMillis(),
              ),
            )
          }
        },
        modifier = Modifier.testTag("confirm_exam_button"),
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
