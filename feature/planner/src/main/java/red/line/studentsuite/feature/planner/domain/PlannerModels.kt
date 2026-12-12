package red.line.studentsuite.feature.planner.domain

import kotlinx.coroutines.flow.Flow
import red.line.studentsuite.core.common.model.LocalizedText

enum class CourseType(val label: LocalizedText) {
  CORE(LocalizedText("تخصصی", "Core")),
  GENERAL(LocalizedText("عمومی", "General")),
  BASIC(LocalizedText("پایه", "Basic")),
  LAB(LocalizedText("آزمایشگاه", "Lab")),
}

enum class CourseStatus(val label: LocalizedText) {
  IN_PROGRESS(LocalizedText("در حال گذراندن", "In Progress")),
  PASSED(LocalizedText("پاس شده", "Passed")),
  FAILED(LocalizedText("مردود", "Failed")),
  DROPPED(LocalizedText("حذف شده", "Dropped")),
}

enum class TaskType(val label: LocalizedText) {
  ASSIGNMENT(LocalizedText("تکلیف", "Assignment")),
  PROJECT(LocalizedText("پروژه", "Project")),
  QUIZ(LocalizedText("کوئیز", "Quiz")),
}

enum class TaskPriority(val level: Int, val label: LocalizedText) {
  LOW(0, LocalizedText("کم", "Low")),
  MEDIUM(1, LocalizedText("متوسط", "Medium")),
  HIGH(2, LocalizedText("بالا", "High")),
  ;

  companion object {
    fun fromLevel(level: Int): TaskPriority =
      entries.firstOrNull { it.level == level } ?: MEDIUM
  }
}

enum class ReminderCategory(val label: LocalizedText) {
  CLASS(LocalizedText("کلاس", "Class")),
  EXAM(LocalizedText("امتحان", "Exam")),
  ASSIGNMENT(LocalizedText("تکلیف", "Assignment")),
  PROJECT(LocalizedText("پروژه", "Project")),
  PERSONAL(LocalizedText("شخصی", "Personal")),
}

data class SemesterItem(
  val id: Long = 0,
  val name: String,
  val academicYear: String,
  val termNumber: Int = 1,
  val isActive: Boolean = false,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

data class CourseItem(
  val id: Long = 0,
  val semesterId: Long? = null,
  val semesterName: String = "",
  val code: String = "",
  val name: String,
  val instructor: String = "",
  val credits: Int = 3,
  val courseType: CourseType = CourseType.CORE,
  val colorHex: Long = 0xFF4F46E5L,
  val description: String = "",
  val finalGrade: Double? = null,
  val status: CourseStatus = CourseStatus.IN_PROGRESS,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

data class ClassScheduleItem(
  val id: Long = 0,
  val courseId: Long? = null,
  val courseName: String,
  val instructor: String = "",
  val location: String = "",
  val dayOfWeek: Int = 0, // 0 = Saturday .. 6 = Friday
  val startMinutes: Int = 8 * 60,
  val endMinutes: Int = 9 * 60 + 30,
  val colorHex: Long = 0xFF4F46E5L,
)

data class PlannerTaskItem(
  val id: Long = 0,
  val courseId: Long? = null,
  val title: String,
  val dueDateMillis: Long,
  val isCompleted: Boolean = false,
  val priority: TaskPriority = TaskPriority.MEDIUM,
  val description: String = "",
  val attachmentUri: String? = null,
  val attachmentName: String? = null,
  val taskType: TaskType = TaskType.ASSIGNMENT,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

data class ExamItem(
  val id: Long = 0,
  val courseId: Long? = null,
  val courseName: String,
  val examDateMillis: Long,
  val startMinutes: Int = 9 * 60,
  val location: String = "",
  val description: String = "",
  val createdAtMillis: Long = System.currentTimeMillis(),
)

data class ReminderItem(
  val id: Long = 0,
  val title: String,
  val notes: String = "",
  val category: ReminderCategory = ReminderCategory.PERSONAL,
  val triggerAtMillis: Long,
  val referenceId: Long? = null,
  val isEnabled: Boolean = true,
  val useExactAlarm: Boolean = false,
  val workRequestTag: String = "",
  val createdAtMillis: Long = System.currentTimeMillis(),
)

data class PlannerSnapshot(
  val semesters: List<SemesterItem> = emptyList(),
  val courses: List<CourseItem> = emptyList(),
  val schedules: List<ClassScheduleItem> = emptyList(),
  val tasks: List<PlannerTaskItem> = emptyList(),
  val exams: List<ExamItem> = emptyList(),
  val reminders: List<ReminderItem> = emptyList(),
)

interface PlannerRepository {
  fun observePlannerSnapshot(): Flow<PlannerSnapshot>

  // Semesters
  suspend fun saveSemester(semester: SemesterItem): Long
  suspend fun setActiveSemester(semesterId: Long)
  suspend fun deleteSemester(semesterId: Long)

  // Courses
  suspend fun saveCourse(course: CourseItem): Long
  suspend fun deleteCourse(courseId: Long)

  // Schedules
  suspend fun saveSchedule(schedule: ClassScheduleItem): Long
  suspend fun deleteSchedule(scheduleId: Long)

  // Tasks & Projects
  suspend fun saveTask(task: PlannerTaskItem): Long
  suspend fun toggleTaskCompleted(taskId: Long, completed: Boolean)
  suspend fun deleteTask(taskId: Long)

  // Exams
  suspend fun saveExam(exam: ExamItem): Long
  suspend fun deleteExam(examId: Long)

  // Reminders
  suspend fun saveReminder(reminder: ReminderItem): Long
  suspend fun setReminderEnabled(reminderId: Long, enabled: Boolean)
  suspend fun deleteReminder(reminderId: Long)
}
