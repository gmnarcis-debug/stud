package red.line.studentsuite.feature.planner

import android.content.Context
import android.util.Log
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import red.line.studentsuite.core.common.dispatchers.AppDispatchers
import red.line.studentsuite.core.database.StudentSuiteDatabase
import red.line.studentsuite.feature.planner.data.RoomPlannerRepository
import red.line.studentsuite.feature.planner.domain.ClassScheduleItem
import red.line.studentsuite.feature.planner.domain.CourseItem
import red.line.studentsuite.feature.planner.domain.CourseStatus
import red.line.studentsuite.feature.planner.domain.ExamItem
import red.line.studentsuite.feature.planner.domain.JalaliDateConverter
import red.line.studentsuite.feature.planner.domain.PlannerTaskItem
import red.line.studentsuite.feature.planner.domain.ReminderCategory
import red.line.studentsuite.feature.planner.domain.ReminderItem
import red.line.studentsuite.feature.planner.domain.SemesterItem
import red.line.studentsuite.feature.planner.domain.TaskPriority
import red.line.studentsuite.feature.planner.reminder.ReminderScheduler

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlannerPersistenceAndReminderTest {

  private lateinit var context: Context
  private lateinit var db: StudentSuiteDatabase
  private lateinit var scheduler: ReminderScheduler
  private lateinit var repository: RoomPlannerRepository

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    if (!WorkManager.isInitialized()) {
      WorkManager.initialize(
        context,
        Configuration.Builder().setMinimumLoggingLevel(Log.DEBUG).build(),
      )
    }
    db = Room.inMemoryDatabaseBuilder(context, StudentSuiteDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    scheduler = ReminderScheduler(context)
    repository = RoomPlannerRepository(
      plannerDao = db.plannerDao(),
      reminderScheduler = scheduler,
      dispatchers = AppDispatchers(),
    )
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun `planner repository persists semesters courses schedules tasks exams and schedules workmanager reminders`() = runTest {
    val sem1 = repository.saveSemester(SemesterItem(name = "مهر ۱۴۰۳", academicYear = "1403-1404", termNumber = 1, isActive = true))
    val courseId = repository.saveCourse(
      CourseItem(
        semesterId = sem1,
        semesterName = "مهر ۱۴۰۳",
        code = "CE301",
        name = "مهندسی نرم‌افزار",
        instructor = "دکتر کریمی",
        credits = 3,
        finalGrade = 18.5,
        status = CourseStatus.PASSED,
      ),
    )

    repository.saveSchedule(
      ClassScheduleItem(
        courseId = courseId,
        courseName = "مهندسی نرم‌افزار",
        instructor = "دکتر کریمی",
        location = "کلاس ۲۰۲",
        dayOfWeek = 0,
        startMinutes = 8 * 60,
        endMinutes = 10 * 60,
      ),
    )

    val dueMillis = JalaliDateConverter.localDateAndMinutesToMillis(LocalDate.now().plusDays(2))
    val taskId = repository.saveTask(
      PlannerTaskItem(
        courseId = courseId,
        title = "تحویل فاز دوم",
        dueDateMillis = dueMillis,
        priority = TaskPriority.HIGH,
      ),
    )
    repository.toggleTaskCompleted(taskId, true)

    repository.saveExam(
      ExamItem(
        courseId = courseId,
        courseName = "مهندسی نرم‌افزار",
        examDateMillis = dueMillis,
        startMinutes = 9 * 60,
        location = "سالن امتحانات",
      ),
    )

    val reminderId = repository.saveReminder(
      ReminderItem(
        title = "امتحان مهندسی نرم‌افزار",
        notes = "مرور دیاگرام‌ها",
        category = ReminderCategory.EXAM,
        triggerAtMillis = System.currentTimeMillis() + 3_600_000L,
        isEnabled = true,
      ),
    )

    val snapshot = repository.observePlannerSnapshot().first()
    assertEquals(1, snapshot.semesters.size)
    assertEquals(1, snapshot.courses.size)
    assertEquals(1, snapshot.schedules.size)
    assertEquals(1, snapshot.tasks.size)
    assertTrue(snapshot.tasks.first().isCompleted)
    assertEquals(1, snapshot.exams.size)
    assertEquals(1, snapshot.reminders.size)

    // Verify WorkManager enqueued unique work for reminder
    val workInfos = WorkManager.getInstance(context)
      .getWorkInfosForUniqueWork(scheduler.uniqueWorkName(reminderId))
      .get()
    assertEquals(1, workInfos.size)
    assertEquals(WorkInfo.State.ENQUEUED, workInfos.first().state)

    // Disabling reminder cancels unique work
    repository.setReminderEnabled(reminderId, false)
    val afterCancel = WorkManager.getInstance(context)
      .getWorkInfosForUniqueWork(scheduler.uniqueWorkName(reminderId))
      .get()
    assertTrue(afterCancel.isEmpty() || afterCancel.first().state == WorkInfo.State.CANCELLED)
  }
}
