package red.line.studentsuite.feature.planner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.feature.planner.domain.CourseItem
import red.line.studentsuite.feature.planner.domain.CourseStatus
import red.line.studentsuite.feature.planner.domain.CourseType
import red.line.studentsuite.feature.planner.domain.FailedCoursePolicy
import red.line.studentsuite.feature.planner.domain.GradeScale
import red.line.studentsuite.feature.planner.domain.SemesterItem
import red.line.studentsuite.feature.planner.domain.TargetGpaReason

val PlannerCourseColors = listOf(
  0xFF4F46E5L,
  0xFF0EA5E9L,
  0xFF10B981L,
  0xFFF59E0BL,
  0xFFEF4444L,
  0xFF8B5CF6L,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoursesAndGpaSection(
  uiState: PlannerUiState,
  onSelectSemester: (Long?) -> Unit,
  onSaveSemester: (SemesterItem) -> Unit,
  onSetActiveSemester: (Long) -> Unit,
  onDeleteSemester: (Long) -> Unit,
  onSaveCourse: (CourseItem) -> Unit,
  onDeleteCourse: (Long) -> Unit,
  onSetGradeScale: (GradeScale) -> Unit,
  onSetFailedPolicy: (FailedCoursePolicy) -> Unit,
  onSetPrecision: (Int) -> Unit,
  onAddHypothetical: (String, Int, Double) -> Unit,
  onRemoveHypothetical: (Long) -> Unit,
  onTargetGpaChanged: (String) -> Unit,
  onRemainingCreditsChanged: (String) -> Unit,
) {
  var showSemesterDialog by remember { mutableStateOf(false) }
  var editingCourse by remember { mutableStateOf<CourseItem?>(null) }
  var showCourseDialog by remember { mutableStateOf(false) }
  var hypoCredits by remember { mutableStateOf("3") }
  var hypoGrade by remember { mutableStateOf("18") }
  var hypoName by remember { mutableStateOf("") }

  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    // 1. Semesters Bar
    StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
      SectionHeader(
        title = LocalizedText("ترم‌های تحصیلی", "Academic Semesters"),
        subtitle = LocalizedText("مدیریت ترم جاری و ترم‌های قبلی", "Manage active & past terms"),
        trailing = {
          OutlinedButton(
            onClick = { showSemesterDialog = true },
            modifier = Modifier.testTag("add_semester_button"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(localized(LocalizedText("ترم جدید", "New Term")))
          }
        },
      )
      Spacer(Modifier.height(10.dp))
      if (uiState.snapshot.semesters.isEmpty()) {
        Text(
          text = localized(
            LocalizedText(
              "هنوز ترمی ثبت نشده است. با «ترم جدید» شروع کنید یا مستقیماً درس اضافه کنید.",
              "No semesters yet. Tap New Term or add a course directly.",
            ),
          ),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilterChip(
            selected = uiState.selectedSemesterId == null,
            onClick = { onSelectSemester(null) },
            label = { Text(localized(LocalizedText("همه ترم‌ها", "All Terms"))) },
          )
          uiState.snapshot.semesters.forEach { sem ->
            FilterChip(
              selected = uiState.selectedSemesterId == sem.id,
              onClick = { onSelectSemester(sem.id) },
              leadingIcon = if (sem.isActive) {
                { Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp)) }
              } else {
                null
              },
              label = { Text("${sem.name} (${sem.academicYear})") },
              modifier = Modifier.testTag("semester_chip_${sem.id}"),
            )
          }
        }
        val currentSem = uiState.snapshot.semesters.firstOrNull { it.id == uiState.selectedSemesterId }
        if (currentSem != null) {
          Spacer(Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (!currentSem.isActive) {
              TextButton(onClick = { onSetActiveSemester(currentSem.id) }) {
                Text(localized(LocalizedText("انتخاب به‌عنوان ترم فعال", "Set Active Term")))
              }
            }
            TextButton(onClick = { onDeleteSemester(currentSem.id) }) {
              Text(
                localized(LocalizedText("حذف ترم", "Delete Term")),
                color = MaterialTheme.colorScheme.error,
              )
            }
          }
        }
      }
    }

    // 2. GPA Dashboard
    StudentSuiteCard(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("gpa_summary_card"),
      containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
    ) {
      SectionHeader(
        title = LocalizedText("کارنامه و معدل", "GPA Summary"),
        subtitle = LocalizedText("محاسبه خودکار بر اساس ضریب واحد دروس", "Credit-weighted GPA engine"),
      )
      Spacer(Modifier.height(12.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        GpaStatBox(
          label = LocalizedText("معدل ترم", "Term GPA"),
          value = uiState.termGpaSummary.formattedGpa,
          modifier = Modifier.weight(1f).testTag("term_gpa_value"),
        )
        GpaStatBox(
          label = LocalizedText("معدل کل", "Cumulative"),
          value = uiState.cumulativeGpaSummary.formattedGpa,
          modifier = Modifier.weight(1f).testTag("cumulative_gpa_value"),
        )
      }
      Spacer(Modifier.height(10.dp))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        StatPill(LocalizedText("پاس‌شده: ${uiState.cumulativeGpaSummary.passedCredits} واحد", "Passed: ${uiState.cumulativeGpaSummary.passedCredits} cr"))
        StatPill(LocalizedText("مردود: ${uiState.cumulativeGpaSummary.failedCredits} واحد", "Failed: ${uiState.cumulativeGpaSummary.failedCredits} cr"))
        StatPill(LocalizedText("در حال گذراندن: ${uiState.cumulativeGpaSummary.inProgressCredits} واحد", "In Progress: ${uiState.cumulativeGpaSummary.inProgressCredits} cr"))
        StatPill(LocalizedText("حذف‌شده: ${uiState.cumulativeGpaSummary.droppedCredits} واحد", "Dropped: ${uiState.cumulativeGpaSummary.droppedCredits} cr"))
      }

      Spacer(Modifier.height(10.dp))
      HorizontalDivider()
      Spacer(Modifier.height(10.dp))

      Text(
        text = localized(LocalizedText("تنظیمات محاسبه معدل", "GPA Rules & Scale")),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
      )
      Spacer(Modifier.height(6.dp))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        FilterChip(
          selected = uiState.gpaConfig.scale == GradeScale.SCALE_20,
          onClick = { onSetGradeScale(GradeScale.SCALE_20) },
          label = { Text(localized(LocalizedText("مقیاس ۰ تا ۲۰", "0–20 Scale"))) },
          modifier = Modifier.testTag("gpa_scale_20"),
        )
        FilterChip(
          selected = uiState.gpaConfig.scale == GradeScale.SCALE_100,
          onClick = { onSetGradeScale(GradeScale.SCALE_100) },
          label = { Text(localized(LocalizedText("مقیاس ۰ تا ۱۰۰", "0–100 Scale"))) },
          modifier = Modifier.testTag("gpa_scale_100"),
        )
        listOf(1, 2, 3).forEach { precision ->
          FilterChip(
            selected = uiState.gpaConfig.decimalPrecision == precision,
            onClick = { onSetPrecision(precision) },
            label = { Text(localized(LocalizedText("$precision رقم اعشار", "$precision dec"))) },
          )
        }
      }
      Spacer(Modifier.height(6.dp))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        FilterChip(
          selected = uiState.gpaConfig.failedPolicy == FailedCoursePolicy.EXCLUDE_RETAKEN_PASSED,
          onClick = { onSetFailedPolicy(FailedCoursePolicy.EXCLUDE_RETAKEN_PASSED) },
          label = { Text(localized(LocalizedText("حذف مردودی پاس‌شده مجدد", "Replace Retaken Fail"))) },
        )
        FilterChip(
          selected = uiState.gpaConfig.failedPolicy == FailedCoursePolicy.INCLUDE_ALL,
          onClick = { onSetFailedPolicy(FailedCoursePolicy.INCLUDE_ALL) },
          label = { Text(localized(LocalizedText("احتساب همه مردودی‌ها", "Include Failed"))) },
        )
        FilterChip(
          selected = uiState.gpaConfig.failedPolicy == FailedCoursePolicy.EXCLUDE_ALL_FAILED,
          onClick = { onSetFailedPolicy(FailedCoursePolicy.EXCLUDE_ALL_FAILED) },
          label = { Text(localized(LocalizedText("نادیده‌گرفتن مردودی‌ها", "Exclude Failed"))) },
        )
      }
    }

    // 3. What-if Simulator & Target GPA Calculator
    StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
      SectionHeader(
        title = LocalizedText("پیش‌بینی و هدف‌گذاری معدل", "What-If & Target GPA"),
        subtitle = LocalizedText("شبیه‌سازی نمره فرضی و محاسبه نمره لازم", "Simulate hypothetical grades or solve for target GPA"),
      )
      Spacer(Modifier.height(10.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedTextField(
          value = hypoName,
          onValueChange = { hypoName = it },
          label = { Text(localized(LocalizedText("نام درس فرضی", "Course"))) },
          singleLine = true,
          modifier = Modifier.weight(1.4f),
        )
        OutlinedTextField(
          value = hypoCredits,
          onValueChange = { hypoCredits = it.filter { ch -> ch.isDigit() } },
          label = { Text(localized(LocalizedText("واحد", "Cr"))) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.weight(0.7f),
        )
        OutlinedTextField(
          value = hypoGrade,
          onValueChange = { hypoGrade = it },
          label = { Text(localized(LocalizedText("نمره", "Grade"))) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.weight(0.9f),
        )
      }
      Spacer(Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedButton(
          onClick = {
            val cr = hypoCredits.toIntOrNull() ?: return@OutlinedButton
            val gr = hypoGrade.replace(',', '.').toDoubleOrNull() ?: return@OutlinedButton
            onAddHypothetical(hypoName, cr, gr)
            hypoName = ""
          },
          modifier = Modifier.testTag("add_hypothetical_button"),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text(localized(LocalizedText("افزودن به شبیه‌سازی", "Add Hypothetical")))
        }
        uiState.projectedGpaSummary?.let { projected ->
          Text(
            text = localized(
              LocalizedText(
                "معدل پیش‌بینی‌شده: ${projected.formattedGpa}",
                "Projected: ${projected.formattedGpa}",
              ),
            ),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
      if (uiState.hypotheticalCourses.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          uiState.hypotheticalCourses.forEach { item ->
            FilterChip(
              selected = true,
              onClick = { onRemoveHypothetical(item.id) },
              label = { Text("${item.name} (${item.credits}×${item.grade}) ✕") },
            )
          }
        }
      }

      Spacer(Modifier.height(12.dp))
      HorizontalDivider()
      Spacer(Modifier.height(12.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = uiState.targetGpaInput,
          onValueChange = onTargetGpaChanged,
          label = { Text(localized(LocalizedText("معدل هدف", "Target GPA"))) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.weight(1f).testTag("target_gpa_input"),
        )
        OutlinedTextField(
          value = uiState.remainingCreditsInput,
          onValueChange = { onRemainingCreditsChanged(it.filter { ch -> ch.isDigit() }) },
          label = { Text(localized(LocalizedText("واحدهای باقیمانده", "Remaining Cr"))) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.weight(1f).testTag("remaining_credits_input"),
        )
      }
      uiState.targetGpaResult?.let { res ->
        Spacer(Modifier.height(8.dp))
        val msg = when (res.reasonKey) {
          TargetGpaReason.VALID_ACHIEVABLE -> LocalizedText(
            "برای رسیدن به معدل ${res.targetGpa} در ${res.remainingCredits} واحد، میانگین نمره ${res.formattedRequiredGrade} لازم است.",
            "You need an average of ${res.formattedRequiredGrade} across ${res.remainingCredits} credits.",
          )
          TargetGpaReason.ALREADY_EXCEEDED_ZERO_NEEDED -> LocalizedText(
            "با معدل فعلی شما حتی با حداقل نمره نیز به هدف می‌رسید.",
            "Target already secured with minimal grades.",
          )
          TargetGpaReason.EXCEEDS_MAX_SCALE -> LocalizedText(
            "نمره مورد نیاز (${res.formattedRequiredGrade}) از سقف مقیاس (${uiState.gpaConfig.scale.maxGrade.toInt()}) بیشتر است.",
            "Required grade (${res.formattedRequiredGrade}) exceeds max scale (${uiState.gpaConfig.scale.maxGrade.toInt()}).",
          )
          TargetGpaReason.INVALID_REMAINING_CREDITS -> LocalizedText(
            "تعداد واحد باقیمانده باید بزرگ‌تر از صفر باشد.",
            "Remaining credits must be greater than zero.",
          )
          TargetGpaReason.INVALID_TARGET_RANGE -> LocalizedText(
            "معدل هدف خارج از بازه مجاز مقیاس است.",
            "Target GPA is outside the valid scale range.",
          )
        }
        Text(
          text = localized(msg),
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.Medium,
          color = if (res.isAchievable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
          modifier = Modifier.testTag("target_gpa_result_text"),
        )
      }
    }

    // 4. Courses List
    val filteredCourses = if (uiState.selectedSemesterId == null) {
      uiState.snapshot.courses
    } else {
      uiState.snapshot.courses.filter { it.semesterId == uiState.selectedSemesterId || it.semesterId == null }
    }

    SectionHeader(
      title = LocalizedText("لیست دروس (${filteredCourses.size})", "Courses (${filteredCourses.size})"),
      trailing = {
        Button(
          onClick = {
            editingCourse = null
            showCourseDialog = true
          },
          modifier = Modifier.testTag("add_course_button"),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text(localized(LocalizedText("افزودن درس", "Add Course")))
        }
      },
    )

    if (filteredCourses.isEmpty()) {
      EmptyStatePanel(
        icon = Icons.Rounded.School,
        title = LocalizedText("درسی در این ترم ثبت نشده", "No Courses Recorded"),
        description = LocalizedText(
          "دروس خود را با تعداد واحد و نمره اضافه کنید تا معدل به‌صورت خودکار محاسبه شود.",
          "Add courses with credits and grades to track GPA automatically.",
        ),
      )
    } else {
      filteredCourses.forEach { course ->
        StudentSuiteCard(modifier = Modifier.fillMaxWidth().testTag("course_card_${course.id}")) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier = Modifier
                .size(12.dp, 44.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(course.colorHex)),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = course.name,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                )
                if (course.code.isNotBlank()) {
                  Text(
                    text = course.code,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              Spacer(Modifier.height(2.dp))
              Text(
                text = buildString {
                  append(localized(LocalizedText("${course.credits} واحد", "${course.credits} cr")))
                  append(" • ")
                  append(localized(course.courseType.label))
                  if (course.instructor.isNotBlank()) {
                    append(" • ")
                    append(course.instructor)
                  }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(Modifier.height(4.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatPill(course.status.label)
                course.finalGrade?.let { g ->
                  StatPill(LocalizedText("نمره: $g", "Grade: $g"))
                }
              }
            }
            IconButton(
              onClick = {
                editingCourse = course
                showCourseDialog = true
              },
            ) {
              Icon(Icons.Rounded.Edit, contentDescription = localized(LocalizedText("ویرایش", "Edit")))
            }
            IconButton(onClick = { onDeleteCourse(course.id) }) {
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

  if (showSemesterDialog) {
    SemesterEditorDialog(
      onDismiss = { showSemesterDialog = false },
      onConfirm = { sem ->
        onSaveSemester(sem)
        showSemesterDialog = false
      },
    )
  }

  if (showCourseDialog) {
    CourseEditorDialog(
      initial = editingCourse,
      semesters = uiState.snapshot.semesters,
      defaultSemesterId = uiState.selectedSemesterId,
      onDismiss = { showCourseDialog = false },
      onConfirm = { course ->
        onSaveCourse(course)
        showCourseDialog = false
      },
    )
  }
}

@Composable
private fun GpaStatBox(
  label: LocalizedText,
  value: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = localized(label),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(4.dp))
      Text(
        text = value,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

@Composable
private fun StatPill(label: LocalizedText) {
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
  ) {
    Text(
      text = localized(label),
      style = MaterialTheme.typography.labelSmall,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}

@Composable
private fun SemesterEditorDialog(
  onDismiss: () -> Unit,
  onConfirm: (SemesterItem) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var academicYear by remember { mutableStateOf("1403-1404") }
  var termNumber by remember { mutableStateOf("1") }
  var isActive by remember { mutableStateOf(true) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(localized(LocalizedText("افزودن ترم تحصیلی", "Add Semester"))) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text(localized(LocalizedText("عنوان ترم (مثلاً مهر ۱۴۰۳)", "Term Name"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("semester_name_input"),
        )
        OutlinedTextField(
          value = academicYear,
          onValueChange = { academicYear = it },
          label = { Text(localized(LocalizedText("سال تحصیلی", "Academic Year"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = termNumber,
          onValueChange = { termNumber = it.filter { ch -> ch.isDigit() } },
          label = { Text(localized(LocalizedText("شماره ترم", "Term #"))) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          Checkbox(checked = isActive, onCheckedChange = { isActive = it })
          Text(localized(LocalizedText("تنظیم به‌عنوان ترم فعال", "Set as active term")))
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (name.isNotBlank()) {
            onConfirm(
              SemesterItem(
                name = name.trim(),
                academicYear = academicYear.trim(),
                termNumber = termNumber.toIntOrNull() ?: 1,
                isActive = isActive,
              ),
            )
          }
        },
        modifier = Modifier.testTag("confirm_semester_button"),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CourseEditorDialog(
  initial: CourseItem?,
  semesters: List<SemesterItem>,
  defaultSemesterId: Long?,
  onDismiss: () -> Unit,
  onConfirm: (CourseItem) -> Unit,
) {
  var name by remember { mutableStateOf(initial?.name ?: "") }
  var code by remember { mutableStateOf(initial?.code ?: "") }
  var instructor by remember { mutableStateOf(initial?.instructor ?: "") }
  var credits by remember { mutableStateOf((initial?.credits ?: 3).toString()) }
  var grade by remember { mutableStateOf(initial?.finalGrade?.toString() ?: "") }
  var description by remember { mutableStateOf(initial?.description ?: "") }
  var status by remember { mutableStateOf(initial?.status ?: CourseStatus.IN_PROGRESS) }
  var type by remember { mutableStateOf(initial?.courseType ?: CourseType.CORE) }
  var colorHex by remember { mutableLongStateOf(initial?.colorHex ?: PlannerCourseColors.first()) }
  var semesterId by remember { mutableStateOf(initial?.semesterId ?: defaultSemesterId) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        localized(
          if (initial == null) LocalizedText("افزودن درس", "Add Course")
          else LocalizedText("ویرایش درس", "Edit Course"),
        ),
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text(localized(LocalizedText("نام درس *", "Course Name *"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("course_name_input"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = code,
            onValueChange = { code = it },
            label = { Text(localized(LocalizedText("کد درس", "Code"))) },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = credits,
            onValueChange = { credits = it.filter { ch -> ch.isDigit() } },
            label = { Text(localized(LocalizedText("واحد", "Credits"))) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(0.7f).testTag("course_credits_input"),
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = instructor,
            onValueChange = { instructor = it },
            label = { Text(localized(LocalizedText("استاد", "Instructor"))) },
            singleLine = true,
            modifier = Modifier.weight(1.2f),
          )
          OutlinedTextField(
            value = grade,
            onValueChange = { grade = it },
            label = { Text(localized(LocalizedText("نمره نهایی", "Grade"))) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(0.8f).testTag("course_grade_input"),
          )
        }
        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text(localized(LocalizedText("توضیحات", "Notes"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (semesters.isNotEmpty()) {
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            semesters.forEach { sem ->
              FilterChip(
                selected = semesterId == sem.id,
                onClick = { semesterId = sem.id },
                label = { Text(sem.name) },
              )
            }
          }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          CourseType.entries.forEach { t ->
            FilterChip(
              selected = type == t,
              onClick = { type = t },
              label = { Text(localized(t.label)) },
            )
          }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          CourseStatus.entries.forEach { st ->
            FilterChip(
              selected = status == st,
              onClick = { status = st },
              label = { Text(localized(st.label)) },
            )
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          PlannerCourseColors.forEach { c ->
            Box(
              modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(Color(c))
                .border(
                  width = if (colorHex == c) 3.dp else 0.dp,
                  color = MaterialTheme.colorScheme.onSurface,
                  shape = CircleShape,
                )
                .clickable { colorHex = c },
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (name.isNotBlank()) {
            val parsedGrade = grade.replace(',', '.').toDoubleOrNull()
            val semName = semesters.firstOrNull { it.id == semesterId }?.name ?: initial?.semesterName.orEmpty()
            onConfirm(
              CourseItem(
                id = initial?.id ?: 0L,
                semesterId = semesterId,
                semesterName = semName,
                code = code.trim(),
                name = name.trim(),
                instructor = instructor.trim(),
                credits = (credits.toIntOrNull() ?: 3).coerceAtLeast(1),
                courseType = type,
                colorHex = colorHex,
                description = description.trim(),
                finalGrade = parsedGrade,
                status = status,
                createdAtMillis = initial?.createdAtMillis ?: System.currentTimeMillis(),
              ),
            )
          }
        },
        modifier = Modifier.testTag("confirm_course_button"),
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
