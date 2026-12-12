package red.line.studentsuite.feature.planner.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import red.line.studentsuite.core.common.dispatchers.AppDispatchers
import red.line.studentsuite.core.database.dao.PlannerDao
import red.line.studentsuite.core.database.entity.ClassScheduleEntity
import red.line.studentsuite.core.database.entity.CourseEntity
import red.line.studentsuite.core.database.entity.ExamEntity
import red.line.studentsuite.core.database.entity.ReminderEntity
import red.line.studentsuite.core.database.entity.SemesterEntity
import red.line.studentsuite.core.database.entity.StudyTaskEntity
import red.line.studentsuite.feature.planner.domain.ClassScheduleItem
import red.line.studentsuite.feature.planner.domain.CourseItem
import red.line.studentsuite.feature.planner.domain.CourseStatus
import red.line.studentsuite.feature.planner.domain.CourseType
import red.line.studentsuite.feature.planner.domain.ExamItem
import red.line.studentsuite.feature.planner.domain.PlannerRepository
import red.line.studentsuite.feature.planner.domain.PlannerSnapshot
import red.line.studentsuite.feature.planner.domain.PlannerTaskItem
import red.line.studentsuite.feature.planner.domain.ReminderCategory
import red.line.studentsuite.feature.planner.domain.ReminderItem
import red.line.studentsuite.feature.planner.domain.SemesterItem
import red.line.studentsuite.feature.planner.domain.TaskPriority
import red.line.studentsuite.feature.planner.domain.TaskType
import red.line.studentsuite.feature.planner.reminder.ReminderScheduler

class RoomPlannerRepository(
  private val plannerDao: PlannerDao,
  private val reminderScheduler: ReminderScheduler,
  private val dispatchers: AppDispatchers = AppDispatchers(),
) : PlannerRepository {

  override fun observePlannerSnapshot(): Flow<PlannerSnapshot> {
    val firstFive = combine(
      plannerDao.observeSemesters(),
      plannerDao.observeAllCourses(),
      plannerDao.observeSchedules(),
      plannerDao.observeAllTasks(),
      plannerDao.observeExams(),
    ) { semesters, courses, schedules, tasks, exams ->
      PlannerSnapshot(
        semesters = semesters.map { it.toDomain() },
        courses = courses.map { it.toDomain() },
        schedules = schedules.map { it.toDomain() },
        tasks = tasks.map { it.toDomain() },
        exams = exams.map { it.toDomain() },
      )
    }

    return combine(
      firstFive,
      plannerDao.observeReminders(),
    ) { snapshot, reminders ->
      snapshot.copy(reminders = reminders.map { it.toDomain() })
    }.flowOn(dispatchers.io)
  }

  override suspend fun saveSemester(semester: SemesterItem): Long = withContext(dispatchers.io) {
    val entity = SemesterEntity(
      id = semester.id,
      name = semester.name.trim(),
      academicYear = semester.academicYear.trim(),
      termNumber = semester.termNumber,
      isActive = semester.isActive,
      createdAtMillis = semester.createdAtMillis,
    )
    val id = plannerDao.insertSemester(entity)
    if (semester.isActive) {
      plannerDao.setActiveSemester(if (semester.id > 0L) semester.id else id)
    }
    id
  }

  override suspend fun setActiveSemester(semesterId: Long) = withContext(dispatchers.io) {
    plannerDao.setActiveSemester(semesterId)
  }

  override suspend fun deleteSemester(semesterId: Long) = withContext(dispatchers.io) {
    plannerDao.deleteSemesterById(semesterId)
  }

  override suspend fun saveCourse(course: CourseItem): Long = withContext(dispatchers.io) {
    plannerDao.upsertCourse(
      CourseEntity(
        id = course.id,
        code = course.code.trim(),
        name = course.name.trim(),
        instructor = course.instructor.trim(),
        credits = course.credits.coerceAtLeast(1),
        semester = course.semesterName.trim(),
        semesterId = course.semesterId,
        courseType = course.courseType.name,
        colorHex = course.colorHex,
        description = course.description.trim(),
        finalGrade = course.finalGrade,
        status = course.status.name,
        createdAtMillis = course.createdAtMillis,
      ),
    )
  }

  override suspend fun deleteCourse(courseId: Long) = withContext(dispatchers.io) {
    plannerDao.deleteCourseById(courseId)
  }

  override suspend fun saveSchedule(schedule: ClassScheduleItem): Long = withContext(dispatchers.io) {
    plannerDao.upsertSchedule(
      ClassScheduleEntity(
        id = schedule.id,
        courseId = schedule.courseId,
        courseName = schedule.courseName.trim(),
        instructor = schedule.instructor.trim(),
        location = schedule.location.trim(),
        dayOfWeek = schedule.dayOfWeek.coerceIn(0, 6),
        startMinutes = schedule.startMinutes.coerceIn(0, 23 * 60 + 58),
        endMinutes = schedule.endMinutes.coerceIn(1, 23 * 60 + 59),
        colorHex = schedule.colorHex,
      ),
    )
  }

  override suspend fun deleteSchedule(scheduleId: Long) = withContext(dispatchers.io) {
    plannerDao.deleteScheduleById(scheduleId)
  }

  override suspend fun saveTask(task: PlannerTaskItem): Long = withContext(dispatchers.io) {
    plannerDao.upsertTask(
      StudyTaskEntity(
        id = task.id,
        courseId = task.courseId,
        title = task.title.trim(),
        dueDateMillis = task.dueDateMillis,
        isCompleted = task.isCompleted,
        priority = task.priority.level,
        description = task.description.trim(),
        attachmentUri = task.attachmentUri,
        attachmentName = task.attachmentName,
        taskType = task.taskType.name,
        createdAtMillis = task.createdAtMillis,
      ),
    )
  }

  override suspend fun toggleTaskCompleted(taskId: Long, completed: Boolean) = withContext(dispatchers.io) {
    plannerDao.updateTaskCompletion(taskId, completed)
  }

  override suspend fun deleteTask(taskId: Long) = withContext(dispatchers.io) {
    plannerDao.deleteTaskById(taskId)
  }

  override suspend fun saveExam(exam: ExamItem): Long = withContext(dispatchers.io) {
    plannerDao.upsertExam(
      ExamEntity(
        id = exam.id,
        courseId = exam.courseId,
        courseName = exam.courseName.trim(),
        examDateMillis = exam.examDateMillis,
        startMinutes = exam.startMinutes.coerceIn(0, 23 * 60 + 59),
        location = exam.location.trim(),
        description = exam.description.trim(),
        createdAtMillis = exam.createdAtMillis,
      ),
    )
  }

  override suspend fun deleteExam(examId: Long) = withContext(dispatchers.io) {
    plannerDao.deleteExamById(examId)
  }

  override suspend fun saveReminder(reminder: ReminderItem): Long = withContext(dispatchers.io) {
    val initialId = plannerDao.upsertReminder(
      ReminderEntity(
        id = reminder.id,
        title = reminder.title.trim(),
        notes = reminder.notes.trim(),
        category = reminder.category.name,
        triggerAtMillis = reminder.triggerAtMillis,
        referenceId = reminder.referenceId,
        isEnabled = reminder.isEnabled,
        useExactAlarm = reminder.useExactAlarm,
        workRequestTag = reminder.workRequestTag,
        createdAtMillis = reminder.createdAtMillis,
      ),
    )
    val effectiveId = if (reminder.id > 0L) reminder.id else initialId
    val tag = reminderScheduler.uniqueWorkName(effectiveId)
    val updated = reminder.copy(id = effectiveId, workRequestTag = tag)
    plannerDao.upsertReminder(
      ReminderEntity(
        id = effectiveId,
        title = updated.title.trim(),
        notes = updated.notes.trim(),
        category = updated.category.name,
        triggerAtMillis = updated.triggerAtMillis,
        referenceId = updated.referenceId,
        isEnabled = updated.isEnabled,
        useExactAlarm = updated.useExactAlarm,
        workRequestTag = tag,
        createdAtMillis = updated.createdAtMillis,
      ),
    )
    if (updated.isEnabled) {
      reminderScheduler.schedule(updated)
    } else {
      reminderScheduler.cancel(effectiveId)
    }
    effectiveId
  }

  override suspend fun setReminderEnabled(reminderId: Long, enabled: Boolean) = withContext(dispatchers.io) {
    plannerDao.updateReminderEnabled(reminderId, enabled)
    if (enabled) {
      val item = plannerDao.observeReminders().firstOrNull()
        ?.firstOrNull { it.id == reminderId }
        ?.toDomain()
      if (item != null) {
        reminderScheduler.schedule(item.copy(isEnabled = true))
      }
    } else {
      reminderScheduler.cancel(reminderId)
    }
  }

  override suspend fun deleteReminder(reminderId: Long) = withContext(dispatchers.io) {
    reminderScheduler.cancel(reminderId)
    plannerDao.deleteReminderById(reminderId)
  }

  private fun SemesterEntity.toDomain() = SemesterItem(
    id = id,
    name = name,
    academicYear = academicYear,
    termNumber = termNumber,
    isActive = isActive,
    createdAtMillis = createdAtMillis,
  )

  private fun CourseEntity.toDomain() = CourseItem(
    id = id,
    semesterId = semesterId,
    semesterName = semester,
    code = code,
    name = name,
    instructor = instructor,
    credits = credits,
    courseType = CourseType.entries.firstOrNull { it.name == courseType } ?: CourseType.CORE,
    colorHex = colorHex,
    description = description,
    finalGrade = finalGrade,
    status = CourseStatus.entries.firstOrNull { it.name == status } ?: CourseStatus.IN_PROGRESS,
    createdAtMillis = createdAtMillis,
  )

  private fun ClassScheduleEntity.toDomain() = ClassScheduleItem(
    id = id,
    courseId = courseId,
    courseName = courseName,
    instructor = instructor,
    location = location,
    dayOfWeek = dayOfWeek,
    startMinutes = startMinutes,
    endMinutes = endMinutes,
    colorHex = colorHex,
  )

  private fun StudyTaskEntity.toDomain() = PlannerTaskItem(
    id = id,
    courseId = courseId,
    title = title,
    dueDateMillis = dueDateMillis,
    isCompleted = isCompleted,
    priority = TaskPriority.fromLevel(priority),
    description = description,
    attachmentUri = attachmentUri,
    attachmentName = attachmentName,
    taskType = TaskType.entries.firstOrNull { it.name == taskType } ?: TaskType.ASSIGNMENT,
    createdAtMillis = createdAtMillis,
  )

  private fun ExamEntity.toDomain() = ExamItem(
    id = id,
    courseId = courseId,
    courseName = courseName,
    examDateMillis = examDateMillis,
    startMinutes = startMinutes,
    location = location,
    description = description,
    createdAtMillis = createdAtMillis,
  )

  private fun ReminderEntity.toDomain() = ReminderItem(
    id = id,
    title = title,
    notes = notes,
    category = ReminderCategory.entries.firstOrNull { it.name == category } ?: ReminderCategory.PERSONAL,
    triggerAtMillis = triggerAtMillis,
    referenceId = referenceId,
    isEnabled = isEnabled,
    useExactAlarm = useExactAlarm,
    workRequestTag = workRequestTag,
    createdAtMillis = createdAtMillis,
  )
}
