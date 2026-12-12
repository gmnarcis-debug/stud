package red.line.studentsuite.feature.planner.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.feature.planner.domain.CalendarDisplayMode
import red.line.studentsuite.feature.planner.domain.CalendarDayCell
import red.line.studentsuite.feature.planner.domain.ClassScheduleItem
import red.line.studentsuite.feature.planner.domain.CourseItem
import red.line.studentsuite.feature.planner.domain.CourseStatus
import red.line.studentsuite.feature.planner.domain.ExamItem
import red.line.studentsuite.feature.planner.domain.FailedCoursePolicy
import red.line.studentsuite.feature.planner.domain.GpaCalculatorEngine
import red.line.studentsuite.feature.planner.domain.GpaConfig
import red.line.studentsuite.feature.planner.domain.GpaSummary
import red.line.studentsuite.feature.planner.domain.GradeScale
import red.line.studentsuite.feature.planner.domain.JalaliDate
import red.line.studentsuite.feature.planner.domain.JalaliDateConverter
import red.line.studentsuite.feature.planner.domain.PlannerRepository
import red.line.studentsuite.feature.planner.domain.PlannerSnapshot
import red.line.studentsuite.feature.planner.domain.PlannerTaskItem
import red.line.studentsuite.feature.planner.domain.ReminderItem
import red.line.studentsuite.feature.planner.domain.ScheduleConflict
import red.line.studentsuite.feature.planner.domain.ScheduleConflictDetector
import red.line.studentsuite.feature.planner.domain.SemesterItem
import red.line.studentsuite.feature.planner.domain.TargetGpaCalculation
import red.line.studentsuite.feature.planner.reminder.ReminderPlatformStatus

enum class PlannerTab(val label: LocalizedText) {
  COURSES_GPA(LocalizedText("درس و معدل", "Courses & GPA")),
  SCHEDULE(LocalizedText("برنامه", "Schedule")),
  TASKS(LocalizedText("تکالیف", "Tasks")),
  EXAMS(LocalizedText("امتحانات", "Exams")),
  REMINDERS(LocalizedText("یادآورها", "Reminders")),
}

enum class TaskFilter(val label: LocalizedText) {
  ALL(LocalizedText("همه", "All")),
  PENDING(LocalizedText("انجام‌نشده", "Pending")),
  COMPLETED(LocalizedText("تکمیل‌شده", "Completed")),
}

enum class TaskSortOrder(val label: LocalizedText) {
  DUE_DATE_ASC(LocalizedText("تاریخ تحویل", "Due Date")),
  PRIORITY_DESC(LocalizedText("اولویت", "Priority")),
}

data class HypotheticalCourse(
  val id: Long,
  val name: String,
  val credits: Int,
  val grade: Double,
)

data class PlannerUiState(
  val activeTab: PlannerTab = PlannerTab.COURSES_GPA,
  val snapshot: PlannerSnapshot = PlannerSnapshot(),
  val selectedSemesterId: Long? = null,
  val gpaConfig: GpaConfig = GpaConfig(),
  val termGpaSummary: GpaSummary = GpaSummary(null, "--", 0, 0, 0, 0, 0, 0),
  val cumulativeGpaSummary: GpaSummary = GpaSummary(null, "--", 0, 0, 0, 0, 0, 0),
  val hypotheticalCourses: List<HypotheticalCourse> = emptyList(),
  val projectedGpaSummary: GpaSummary? = null,
  val targetGpaInput: String = "17.5",
  val remainingCreditsInput: String = "18",
  val targetGpaResult: TargetGpaCalculation? = null,
  // Schedule
  val selectedDayOfWeek: Int = 0,
  val showFullWeekSchedule: Boolean = true,
  val scheduleConflicts: Map<Long, List<ScheduleConflict>> = emptyMap(),
  // Tasks
  val taskFilter: TaskFilter = TaskFilter.ALL,
  val taskSortOrder: TaskSortOrder = TaskSortOrder.DUE_DATE_ASC,
  val visibleTasks: List<PlannerTaskItem> = emptyList(),
  // Calendar & Exams
  val calendarMode: CalendarDisplayMode = CalendarDisplayMode.JALALI,
  val calendarJalaliYear: Int = JalaliDateConverter.gregorianToJalali(LocalDate.now()).year,
  val calendarJalaliMonth: Int = JalaliDateConverter.gregorianToJalali(LocalDate.now()).month,
  val calendarGregorianYear: Int = LocalDate.now().year,
  val calendarGregorianMonth: Int = LocalDate.now().monthValue,
  val selectedCalendarDate: LocalDate = LocalDate.now(),
  val calendarCells: List<CalendarDayCell> = emptyList(),
  // Reminders
  val reminderPlatformStatus: ReminderPlatformStatus = ReminderPlatformStatus(),
)

private data class PlannerControlState(
  val activeTab: PlannerTab = PlannerTab.COURSES_GPA,
  val selectedSemesterId: Long? = null,
  val gpaConfig: GpaConfig = GpaConfig(),
  val hypotheticalCourses: List<HypotheticalCourse> = emptyList(),
  val targetGpaInput: String = "17.5",
  val remainingCreditsInput: String = "18",
  val selectedDayOfWeek: Int = 0,
  val showFullWeekSchedule: Boolean = true,
  val taskFilter: TaskFilter = TaskFilter.ALL,
  val taskSortOrder: TaskSortOrder = TaskSortOrder.DUE_DATE_ASC,
  val calendarMode: CalendarDisplayMode = CalendarDisplayMode.JALALI,
  val calendarJalaliYear: Int = JalaliDateConverter.gregorianToJalali(LocalDate.now()).year,
  val calendarJalaliMonth: Int = JalaliDateConverter.gregorianToJalali(LocalDate.now()).month,
  val calendarGregorianYear: Int = LocalDate.now().year,
  val calendarGregorianMonth: Int = LocalDate.now().monthValue,
  val selectedCalendarDate: LocalDate = LocalDate.now(),
  val reminderPlatformStatus: ReminderPlatformStatus = ReminderPlatformStatus(),
)

class PlannerViewModel(
  private val repository: PlannerRepository,
  private val gpaEngine: GpaCalculatorEngine = GpaCalculatorEngine(),
  private val conflictDetector: ScheduleConflictDetector = ScheduleConflictDetector(),
  private val platformStatusProvider: () -> ReminderPlatformStatus = { ReminderPlatformStatus() },
) : ViewModel() {

  private val controlState = MutableStateFlow(
    PlannerControlState(
      selectedDayOfWeek = JalaliDateConverter.saturdayBasedDayOfWeek(LocalDate.now()),
      reminderPlatformStatus = platformStatusProvider(),
    ),
  )

  val uiState: StateFlow<PlannerUiState> = combine(
    repository.observePlannerSnapshot(),
    controlState,
  ) { snapshot, control ->
    val activeSemester = snapshot.semesters.firstOrNull { it.isActive } ?: snapshot.semesters.firstOrNull()
    val effectiveSemesterId = control.selectedSemesterId ?: activeSemester?.id

    val termSummary = gpaEngine.computeTermSummary(snapshot.courses, effectiveSemesterId, control.gpaConfig)
    val cumulativeSummary = gpaEngine.computeCumulativeSummary(snapshot.courses, control.gpaConfig)

    val projectedSummary = if (control.hypotheticalCourses.isNotEmpty()) {
      val fakeCourses = control.hypotheticalCourses.map { h ->
        CourseItem(
          id = -h.id,
          name = h.name,
          credits = h.credits,
          finalGrade = h.grade,
          status = if (h.grade >= control.gpaConfig.scale.passGrade) CourseStatus.PASSED else CourseStatus.FAILED,
        )
      }
      gpaEngine.simulateWithHypothetical(snapshot.courses, fakeCourses, control.gpaConfig)
    } else {
      null
    }

    val targetGpaVal = control.targetGpaInput.replace(',', '.').toDoubleOrNull()
    val remCreditsVal = control.remainingCreditsInput.toIntOrNull()
    val targetResult = if (targetGpaVal != null && remCreditsVal != null) {
      gpaEngine.calculateRequiredGradeForTarget(
        existingCourses = snapshot.courses,
        remainingCredits = remCreditsVal,
        targetGpa = targetGpaVal,
        config = control.gpaConfig,
      )
    } else {
      null
    }

    val conflicts = conflictDetector.findAllConflicts(snapshot.schedules)

    val filteredTasks = snapshot.tasks.filter { task ->
      when (control.taskFilter) {
        TaskFilter.ALL -> true
        TaskFilter.PENDING -> !task.isCompleted
        TaskFilter.COMPLETED -> task.isCompleted
      }
    }
    val sortedTasks = when (control.taskSortOrder) {
      TaskSortOrder.DUE_DATE_ASC -> filteredTasks.sortedWith(
        compareBy<PlannerTaskItem> { it.isCompleted }.thenBy { it.dueDateMillis },
      )
      TaskSortOrder.PRIORITY_DESC -> filteredTasks.sortedWith(
        compareBy<PlannerTaskItem> { it.isCompleted }
          .thenByDescending { it.priority.level }
          .thenBy { it.dueDateMillis },
      )
    }

    val cells = when (control.calendarMode) {
      CalendarDisplayMode.JALALI -> JalaliDateConverter.buildJalaliMonthGrid(
        jalaliYear = control.calendarJalaliYear,
        jalaliMonth = control.calendarJalaliMonth,
      )
      CalendarDisplayMode.GREGORIAN -> JalaliDateConverter.buildGregorianMonthGrid(
        year = control.calendarGregorianYear,
        month = control.calendarGregorianMonth,
      )
    }

    PlannerUiState(
      activeTab = control.activeTab,
      snapshot = snapshot,
      selectedSemesterId = effectiveSemesterId,
      gpaConfig = control.gpaConfig,
      termGpaSummary = termSummary,
      cumulativeGpaSummary = cumulativeSummary,
      hypotheticalCourses = control.hypotheticalCourses,
      projectedGpaSummary = projectedSummary,
      targetGpaInput = control.targetGpaInput,
      remainingCreditsInput = control.remainingCreditsInput,
      targetGpaResult = targetResult,
      selectedDayOfWeek = control.selectedDayOfWeek,
      showFullWeekSchedule = control.showFullWeekSchedule,
      scheduleConflicts = conflicts,
      taskFilter = control.taskFilter,
      taskSortOrder = control.taskSortOrder,
      visibleTasks = sortedTasks,
      calendarMode = control.calendarMode,
      calendarJalaliYear = control.calendarJalaliYear,
      calendarJalaliMonth = control.calendarJalaliMonth,
      calendarGregorianYear = control.calendarGregorianYear,
      calendarGregorianMonth = control.calendarGregorianMonth,
      selectedCalendarDate = control.selectedCalendarDate,
      calendarCells = cells,
      reminderPlatformStatus = control.reminderPlatformStatus,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = PlannerUiState(),
  )

  fun selectTab(tab: PlannerTab) {
    controlState.update { it.copy(activeTab = tab) }
  }

  fun selectSemester(semesterId: Long?) {
    controlState.update { it.copy(selectedSemesterId = semesterId) }
  }

  fun saveSemester(semester: SemesterItem) {
    viewModelScope.launch {
      val id = repository.saveSemester(semester)
      if (semester.isActive || controlState.value.selectedSemesterId == null) {
        controlState.update { it.copy(selectedSemesterId = if (semester.id > 0L) semester.id else id) }
      }
    }
  }

  fun setActiveSemester(semesterId: Long) {
    viewModelScope.launch {
      repository.setActiveSemester(semesterId)
      controlState.update { it.copy(selectedSemesterId = semesterId) }
    }
  }

  fun deleteSemester(semesterId: Long) {
    viewModelScope.launch {
      repository.deleteSemester(semesterId)
      if (controlState.value.selectedSemesterId == semesterId) {
        controlState.update { it.copy(selectedSemesterId = null) }
      }
    }
  }

  fun saveCourse(course: CourseItem) {
    viewModelScope.launch { repository.saveCourse(course) }
  }

  fun deleteCourse(courseId: Long) {
    viewModelScope.launch { repository.deleteCourse(courseId) }
  }

  fun setGradeScale(scale: GradeScale) {
    controlState.update { it.copy(gpaConfig = it.gpaConfig.copy(scale = scale)) }
  }

  fun setFailedPolicy(policy: FailedCoursePolicy) {
    controlState.update { it.copy(gpaConfig = it.gpaConfig.copy(failedPolicy = policy)) }
  }

  fun setDecimalPrecision(precision: Int) {
    controlState.update { it.copy(gpaConfig = it.gpaConfig.copy(decimalPrecision = precision.coerceIn(1, 3))) }
  }

  fun addHypotheticalCourse(name: String, credits: Int, grade: Double) {
    if (credits <= 0 || grade < 0.0) return
    val nextId = System.nanoTime()
    controlState.update {
      it.copy(
        hypotheticalCourses = it.hypotheticalCourses + HypotheticalCourse(
          id = nextId,
          name = name.ifBlank { "درس فرضی" },
          credits = credits,
          grade = grade,
        ),
      )
    }
  }

  fun removeHypotheticalCourse(id: Long) {
    controlState.update {
      it.copy(hypotheticalCourses = it.hypotheticalCourses.filterNot { item -> item.id == id })
    }
  }

  fun onTargetGpaInputChanged(value: String) {
    controlState.update { it.copy(targetGpaInput = value) }
  }

  fun onRemainingCreditsInputChanged(value: String) {
    controlState.update { it.copy(remainingCreditsInput = value) }
  }

  // Schedules
  fun selectScheduleDay(dayOfWeek: Int) {
    controlState.update { it.copy(selectedDayOfWeek = dayOfWeek.coerceIn(0, 6), showFullWeekSchedule = false) }
  }

  fun setShowFullWeekSchedule(fullWeek: Boolean) {
    controlState.update { it.copy(showFullWeekSchedule = fullWeek) }
  }

  fun previewScheduleConflicts(
    candidate: ClassScheduleItem,
    existingSchedules: List<ClassScheduleItem>,
  ): List<ScheduleConflict> = conflictDetector.findConflicts(candidate, existingSchedules)

  fun saveSchedule(schedule: ClassScheduleItem) {
    viewModelScope.launch { repository.saveSchedule(schedule) }
  }

  fun deleteSchedule(scheduleId: Long) {
    viewModelScope.launch { repository.deleteSchedule(scheduleId) }
  }

  // Tasks
  fun setTaskFilter(filter: TaskFilter) {
    controlState.update { it.copy(taskFilter = filter) }
  }

  fun setTaskSortOrder(order: TaskSortOrder) {
    controlState.update { it.copy(taskSortOrder = order) }
  }

  fun saveTask(task: PlannerTaskItem) {
    viewModelScope.launch { repository.saveTask(task) }
  }

  fun toggleTaskCompleted(taskId: Long, completed: Boolean) {
    viewModelScope.launch { repository.toggleTaskCompleted(taskId, completed) }
  }

  fun deleteTask(taskId: Long) {
    viewModelScope.launch { repository.deleteTask(taskId) }
  }

  // Calendar & Exams
  fun setCalendarMode(mode: CalendarDisplayMode) {
    controlState.update { state ->
      val selected = state.selectedCalendarDate
      val j = JalaliDateConverter.gregorianToJalali(selected)
      state.copy(
        calendarMode = mode,
        calendarJalaliYear = j.year,
        calendarJalaliMonth = j.month,
        calendarGregorianYear = selected.year,
        calendarGregorianMonth = selected.monthValue,
      )
    }
  }

  fun navigateCalendarMonth(delta: Int) {
    controlState.update { state ->
      if (state.calendarMode == CalendarDisplayMode.JALALI) {
        var year = state.calendarJalaliYear
        var month = state.calendarJalaliMonth + delta
        while (month > 12) {
          month -= 12
          year += 1
        }
        while (month < 1) {
          month += 12
          year -= 1
        }
        state.copy(calendarJalaliYear = year, calendarJalaliMonth = month)
      } else {
        val base = LocalDate.of(state.calendarGregorianYear, state.calendarGregorianMonth, 1)
          .plusMonths(delta.toLong())
        state.copy(calendarGregorianYear = base.year, calendarGregorianMonth = base.monthValue)
      }
    }
  }

  fun selectCalendarDate(date: LocalDate) {
    val j = JalaliDateConverter.gregorianToJalali(date)
    controlState.update {
      it.copy(
        selectedCalendarDate = date,
        calendarJalaliYear = j.year,
        calendarJalaliMonth = j.month,
        calendarGregorianYear = date.year,
        calendarGregorianMonth = date.monthValue,
      )
    }
  }

  fun saveExam(exam: ExamItem) {
    viewModelScope.launch { repository.saveExam(exam) }
  }

  fun deleteExam(examId: Long) {
    viewModelScope.launch { repository.deleteExam(examId) }
  }

  // Reminders
  fun refreshPlatformStatus() {
    controlState.update { it.copy(reminderPlatformStatus = platformStatusProvider()) }
  }

  fun saveReminder(reminder: ReminderItem) {
    viewModelScope.launch {
      repository.saveReminder(reminder)
      refreshPlatformStatus()
    }
  }

  fun toggleReminderEnabled(reminderId: Long, enabled: Boolean) {
    viewModelScope.launch {
      repository.setReminderEnabled(reminderId, enabled)
      refreshPlatformStatus()
    }
  }

  fun deleteReminder(reminderId: Long) {
    viewModelScope.launch { repository.deleteReminder(reminderId) }
  }

  fun formatExamDateLabel(dateMillis: Long, isFa: Boolean): String {
    val localDate = JalaliDateConverter.millisToLocalDate(dateMillis, ZoneId.systemDefault())
    val j = JalaliDateConverter.gregorianToJalali(localDate)
    return if (isFa) {
      "${j.formatVerboseFa()} (${localDate})"
    } else {
      "$localDate (${j.formatNumeric()})"
    }
  }

  fun formatJalaliDate(jalali: JalaliDate, isFa: Boolean): String =
    if (isFa) jalali.formatVerboseFa() else jalali.formatNumeric()

  class Factory(
    private val repository: PlannerRepository,
    private val platformStatusProvider: () -> ReminderPlatformStatus = { ReminderPlatformStatus() },
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      PlannerViewModel(
        repository = repository,
        platformStatusProvider = platformStatusProvider,
      ) as T
  }
}
