package red.line.studentsuite.feature.planner.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.feature.planner.domain.CalendarDisplayMode
import red.line.studentsuite.feature.planner.domain.ClassScheduleItem
import red.line.studentsuite.feature.planner.domain.CourseItem
import red.line.studentsuite.feature.planner.domain.ExamItem
import red.line.studentsuite.feature.planner.domain.FailedCoursePolicy
import red.line.studentsuite.feature.planner.domain.GradeScale
import red.line.studentsuite.feature.planner.domain.PlannerTaskItem
import red.line.studentsuite.feature.planner.domain.ReminderItem
import red.line.studentsuite.feature.planner.domain.ScheduleConflict
import red.line.studentsuite.feature.planner.domain.SemesterItem

@Composable
fun PlannerScreen(
  uiState: PlannerUiState,
  onSelectTab: (PlannerTab) -> Unit,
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
  onSelectScheduleDay: (Int) -> Unit,
  onToggleFullWeekSchedule: (Boolean) -> Unit,
  onPreviewScheduleConflicts: (ClassScheduleItem) -> List<ScheduleConflict>,
  onSaveSchedule: (ClassScheduleItem) -> Unit,
  onDeleteSchedule: (Long) -> Unit,
  onSetTaskFilter: (TaskFilter) -> Unit,
  onSetTaskSortOrder: (TaskSortOrder) -> Unit,
  onSaveTask: (PlannerTaskItem) -> Unit,
  onToggleTaskCompleted: (Long, Boolean) -> Unit,
  onDeleteTask: (Long) -> Unit,
  onSetCalendarMode: (CalendarDisplayMode) -> Unit,
  onNavigateCalendarMonth: (Int) -> Unit,
  onSelectCalendarDate: (LocalDate) -> Unit,
  onSaveExam: (ExamItem) -> Unit,
  onDeleteExam: (Long) -> Unit,
  onSaveReminder: (ReminderItem) -> Unit,
  onToggleReminderEnabled: (Long, Boolean) -> Unit,
  onDeleteReminder: (Long) -> Unit,
  onRefreshReminderPlatformStatus: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("planner_screen"),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 880.dp)
        .testTag("planner_lazy_column"),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          PlannerTab.entries.forEach { tab ->
            FilterChip(
              selected = uiState.activeTab == tab,
              onClick = { onSelectTab(tab) },
              label = { Text(localized(tab.label)) },
              modifier = Modifier.testTag("planner_tab_${tab.name}"),
            )
          }
        }
      }

      item {
        when (uiState.activeTab) {
          PlannerTab.COURSES_GPA -> CoursesAndGpaSection(
            uiState = uiState,
            onSelectSemester = onSelectSemester,
            onSaveSemester = onSaveSemester,
            onSetActiveSemester = onSetActiveSemester,
            onDeleteSemester = onDeleteSemester,
            onSaveCourse = onSaveCourse,
            onDeleteCourse = onDeleteCourse,
            onSetGradeScale = onSetGradeScale,
            onSetFailedPolicy = onSetFailedPolicy,
            onSetPrecision = onSetPrecision,
            onAddHypothetical = onAddHypothetical,
            onRemoveHypothetical = onRemoveHypothetical,
            onTargetGpaChanged = onTargetGpaChanged,
            onRemainingCreditsChanged = onRemainingCreditsChanged,
          )
          PlannerTab.SCHEDULE -> ScheduleSection(
            uiState = uiState,
            onSelectDay = onSelectScheduleDay,
            onToggleFullWeek = onToggleFullWeekSchedule,
            onPreviewConflicts = onPreviewScheduleConflicts,
            onSaveSchedule = onSaveSchedule,
            onDeleteSchedule = onDeleteSchedule,
          )
          PlannerTab.TASKS -> TasksSection(
            uiState = uiState,
            onSetFilter = onSetTaskFilter,
            onSetSortOrder = onSetTaskSortOrder,
            onSaveTask = onSaveTask,
            onToggleCompleted = onToggleTaskCompleted,
            onDeleteTask = onDeleteTask,
          )
          PlannerTab.EXAMS -> ExamsCalendarSection(
            uiState = uiState,
            onSetCalendarMode = onSetCalendarMode,
            onNavigateMonth = onNavigateCalendarMonth,
            onSelectDate = onSelectCalendarDate,
            onSaveExam = onSaveExam,
            onDeleteExam = onDeleteExam,
          )
          PlannerTab.REMINDERS -> RemindersSection(
            uiState = uiState,
            onSaveReminder = onSaveReminder,
            onToggleReminder = onToggleReminderEnabled,
            onDeleteReminder = onDeleteReminder,
            onRefreshPlatformStatus = onRefreshReminderPlatformStatus,
          )
        }
      }
    }
  }
}
