package red.line.studentsuite.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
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
import red.line.studentsuite.core.common.model.StudentTool
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.database.entity.CourseEntity
import red.line.studentsuite.core.database.entity.NoteEntity
import red.line.studentsuite.core.database.repository.RoomLocalActivityRepository

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudentDatabaseTest {
  private lateinit var db: StudentSuiteDatabase

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(context, StudentSuiteDatabase::class.java)
      .allowMainThreadQueries()
      .build()
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun `activity repository records observes and clears tool launches`() = runTest {
    val repo = RoomLocalActivityRepository(
      recentActivityDao = db.recentActivityDao(),
      workspaceContentDao = db.workspaceContentDao(),
    )

    assertTrue(repo.observeRecentActivities().first().isEmpty())

    val recordResult = repo.recordToolOpened(StudentTool.NOTES)
    assertTrue(recordResult is AppResult.Success)

    val list = repo.observeRecentActivities().first()
    assertEquals(1, list.size)
    assertEquals(StudentTool.NOTES.id, list.first().toolId)

    repo.clearRecentActivities()
    assertTrue(repo.observeRecentActivities().first().isEmpty())
  }

  @Test
  fun `workspace stats reflect inserted notes and courses`() = runTest {
    val repo = RoomLocalActivityRepository(
      recentActivityDao = db.recentActivityDao(),
      workspaceContentDao = db.workspaceContentDao(),
    )

    db.workspaceContentDao().insertCourse(
      CourseEntity(
        code = "CS101",
        name = "Algorithms",
        instructor = "Dr. Rezaei",
        credits = 3,
        semester = "1405-1",
      ),
    )
    db.workspaceContentDao().insertNote(
      NoteEntity(
        title = "Lecture 1",
        contentPreview = "Asymptotic complexity",
      ),
    )

    val stats = repo.observeWorkspaceStats().first()
    assertEquals(1, stats.courseCount)
    assertEquals(1, stats.noteCount)
  }

  @Test
  fun `calculator history dao persists and clears expressions`() = runTest {
    val dao = db.calculatorHistoryDao()
    val id = dao.insertHistory(
      red.line.studentsuite.core.database.entity.CalculationHistoryEntity(
        expression = "sin(30)+5",
        result = "5.5",
        angleUnit = "DEG",
      ),
    )
    val items = dao.observeHistory().first()
    assertEquals(1, items.size)
    assertEquals("5.5", items.first().result)

    dao.deleteById(id)
    assertTrue(dao.observeHistory().first().isEmpty())
  }

  @Test
  fun `migration 1 to 2 preserves existing courses tasks notes and enables new planner tables`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "migration_test_${System.nanoTime()}.db"
    val dbFile = context.getDatabasePath(dbName)
    dbFile.parentFile?.mkdirs()

    // Create genuine v1 SQLite schema and insert Phase 1 records
    val rawDb = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(dbFile, null)
    rawDb.execSQL("PRAGMA user_version = 1")
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `recent_activities` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `toolId` TEXT NOT NULL,
        `titleFa` TEXT NOT NULL,
        `titleEn` TEXT NOT NULL,
        `subtitleFa` TEXT NOT NULL,
        `subtitleEn` TEXT NOT NULL,
        `createdAtMillis` INTEGER NOT NULL
      )
      """.trimIndent(),
    )
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `courses` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `code` TEXT NOT NULL,
        `name` TEXT NOT NULL,
        `instructor` TEXT NOT NULL,
        `credits` INTEGER NOT NULL,
        `semester` TEXT NOT NULL,
        `createdAtMillis` INTEGER NOT NULL
      )
      """.trimIndent(),
    )
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `notes` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `courseId` INTEGER,
        `title` TEXT NOT NULL,
        `contentPreview` TEXT NOT NULL,
        `pageCount` INTEGER NOT NULL,
        `updatedAtMillis` INTEGER NOT NULL
      )
      """.trimIndent(),
    )
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `study_tasks` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `courseId` INTEGER,
        `title` TEXT NOT NULL,
        `dueDateMillis` INTEGER NOT NULL,
        `isCompleted` INTEGER NOT NULL,
        `priority` INTEGER NOT NULL
      )
      """.trimIndent(),
    )
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `study_decks` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `courseId` INTEGER,
        `title` TEXT NOT NULL,
        `cardCount` INTEGER NOT NULL,
        `lastReviewedMillis` INTEGER NOT NULL
      )
      """.trimIndent(),
    )
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `local_files` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `name` TEXT NOT NULL,
        `folder` TEXT NOT NULL,
        `mimeType` TEXT NOT NULL,
        `sizeBytes` INTEGER NOT NULL,
        `relativePath` TEXT NOT NULL,
        `updatedAtMillis` INTEGER NOT NULL
      )
      """.trimIndent(),
    )
    rawDb.execSQL(
      "INSERT INTO `courses` (`id`, `code`, `name`, `instructor`, `credits`, `semester`, `createdAtMillis`) VALUES (1, 'CE101', 'Algorithms', 'Dr. Ahmadi', 3, '1403-1', 1000)",
    )
    rawDb.execSQL(
      "INSERT INTO `study_tasks` (`id`, `courseId`, `title`, `dueDateMillis`, `isCompleted`, `priority`) VALUES (1, 1, 'Homework 1', 2000, 0, 2)",
    )
    rawDb.execSQL(
      "INSERT INTO `notes` (`id`, `courseId`, `title`, `contentPreview`, `pageCount`, `updatedAtMillis`) VALUES (1, 1, 'Intro', 'Preview', 1, 3000)",
    )
    rawDb.close()

    val migratedDb = Room.databaseBuilder(context, StudentSuiteDatabase::class.java, dbName)
      .addMigrations(StudentSuiteDatabase.MIGRATION_1_2, StudentSuiteDatabase.MIGRATION_2_3)
      .allowMainThreadQueries()
      .build()
    try {
      val courses = migratedDb.plannerDao().observeAllCourses().first()
      val tasks = migratedDb.plannerDao().observeAllTasks().first()
      val notes = migratedDb.workspaceContentDao().observeNotes().first()
      assertEquals(1, courses.size)
      assertEquals("Algorithms", courses.first().name)
      assertEquals("IN_PROGRESS", courses.first().status)
      assertEquals(1, tasks.size)
      assertEquals("Homework 1", tasks.first().title)
      assertEquals(1, notes.size)
    } finally {
      migratedDb.close()
      dbFile.delete()
    }
  }

  @Test
  fun `migration 2 to 3 preserves existing notes courses decks and seeds notebook pages`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "migration_2_3_test_${System.nanoTime()}.db"
    val dbFile = context.getDatabasePath(dbName)
    dbFile.parentFile?.mkdirs()

    val rawDb = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(dbFile, null)
    rawDb.execSQL("PRAGMA user_version = 2")
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `recent_activities` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `toolId` TEXT NOT NULL,
        `titleFa` TEXT NOT NULL,
        `titleEn` TEXT NOT NULL,
        `subtitleFa` TEXT NOT NULL,
        `subtitleEn` TEXT NOT NULL,
        `createdAtMillis` INTEGER NOT NULL
      )
      """.trimIndent(),
    )
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `semesters` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `name` TEXT NOT NULL,
        `academicYear` TEXT NOT NULL,
        `termNumber` INTEGER NOT NULL,
        `isActive` INTEGER NOT NULL,
        `createdAtMillis` INTEGER NOT NULL
      )
      """.trimIndent(),
    )
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `courses` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `code` TEXT NOT NULL,
        `name` TEXT NOT NULL,
        `instructor` TEXT NOT NULL,
        `credits` INTEGER NOT NULL,
        `semester` TEXT NOT NULL,
        `semesterId` INTEGER,
        `courseType` TEXT NOT NULL,
        `colorHex` INTEGER NOT NULL,
        `description` TEXT NOT NULL,
        `finalGrade` REAL,
        `status` TEXT NOT NULL,
        `createdAtMillis` INTEGER NOT NULL,
        FOREIGN KEY(`semesterId`) REFERENCES `semesters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
      )
      """.trimIndent(),
    )
    rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_courses_semesterId` ON `courses` (`semesterId`)")
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `notes` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `courseId` INTEGER,
        `title` TEXT NOT NULL,
        `contentPreview` TEXT NOT NULL,
        `pageCount` INTEGER NOT NULL,
        `updatedAtMillis` INTEGER NOT NULL
      )
      """.trimIndent(),
    )
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `study_tasks` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `courseId` INTEGER,
        `title` TEXT NOT NULL,
        `dueDateMillis` INTEGER NOT NULL,
        `isCompleted` INTEGER NOT NULL,
        `priority` INTEGER NOT NULL,
        `description` TEXT NOT NULL,
        `attachmentUri` TEXT,
        `attachmentName` TEXT,
        `taskType` TEXT NOT NULL,
        `createdAtMillis` INTEGER NOT NULL,
        FOREIGN KEY(`courseId`) REFERENCES `courses`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
      )
      """.trimIndent(),
    )
    rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_study_tasks_courseId` ON `study_tasks` (`courseId`)")
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `study_decks` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `courseId` INTEGER,
        `title` TEXT NOT NULL,
        `cardCount` INTEGER NOT NULL,
        `lastReviewedMillis` INTEGER NOT NULL
      )
      """.trimIndent(),
    )
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `local_files` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `name` TEXT NOT NULL,
        `folder` TEXT NOT NULL,
        `mimeType` TEXT NOT NULL,
        `sizeBytes` INTEGER NOT NULL,
        `relativePath` TEXT NOT NULL,
        `updatedAtMillis` INTEGER NOT NULL
      )
      """.trimIndent(),
    )
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `calculation_history` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `expression` TEXT NOT NULL,
        `result` TEXT NOT NULL,
        `angleUnit` TEXT NOT NULL,
        `createdAtMillis` INTEGER NOT NULL
      )
      """.trimIndent(),
    )
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `class_schedules` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `courseId` INTEGER,
        `courseName` TEXT NOT NULL,
        `instructor` TEXT NOT NULL,
        `location` TEXT NOT NULL,
        `dayOfWeek` INTEGER NOT NULL,
        `startMinutes` INTEGER NOT NULL,
        `endMinutes` INTEGER NOT NULL,
        `colorHex` INTEGER NOT NULL,
        FOREIGN KEY(`courseId`) REFERENCES `courses`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
      )
      """.trimIndent(),
    )
    rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_class_schedules_courseId` ON `class_schedules` (`courseId`)")
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `exams` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `courseId` INTEGER,
        `courseName` TEXT NOT NULL,
        `examDateMillis` INTEGER NOT NULL,
        `startMinutes` INTEGER NOT NULL,
        `location` TEXT NOT NULL,
        `description` TEXT NOT NULL,
        `createdAtMillis` INTEGER NOT NULL,
        FOREIGN KEY(`courseId`) REFERENCES `courses`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
      )
      """.trimIndent(),
    )
    rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_exams_courseId` ON `exams` (`courseId`)")
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `reminders` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `title` TEXT NOT NULL,
        `notes` TEXT NOT NULL,
        `category` TEXT NOT NULL,
        `triggerAtMillis` INTEGER NOT NULL,
        `referenceId` INTEGER,
        `isEnabled` INTEGER NOT NULL,
        `useExactAlarm` INTEGER NOT NULL,
        `workRequestTag` TEXT NOT NULL,
        `createdAtMillis` INTEGER NOT NULL
      )
      """.trimIndent(),
    )
    rawDb.execSQL(
      "INSERT INTO `courses` (`id`, `code`, `name`, `instructor`, `credits`, `semester`, `semesterId`, `courseType`, `colorHex`, `description`, `finalGrade`, `status`, `createdAtMillis`) VALUES (10, 'MATH201', 'Linear Algebra', 'Dr. Nouri', 3, '1404-1', NULL, 'CORE', 4283385317, '', NULL, 'IN_PROGRESS', 1000)",
    )
    rawDb.execSQL(
      "INSERT INTO `notes` (`id`, `courseId`, `title`, `contentPreview`, `pageCount`, `updatedAtMillis`) VALUES (5, 10, 'Eigenvalues', 'Det(A - λI) = 0', 1, 5000)",
    )
    rawDb.execSQL(
      "INSERT INTO `study_decks` (`id`, `courseId`, `title`, `cardCount`, `lastReviewedMillis`) VALUES (7, 10, 'Matrix Formulas', 2, 6000)",
    )
    rawDb.close()

    val migratedDb = Room.databaseBuilder(context, StudentSuiteDatabase::class.java, dbName)
      .addMigrations(StudentSuiteDatabase.MIGRATION_1_2, StudentSuiteDatabase.MIGRATION_2_3)
      .allowMainThreadQueries()
      .build()
    try {
      val notebooks = migratedDb.notesDao().observeAllNotebooks().first()
      assertEquals(1, notebooks.size)
      assertEquals("Eigenvalues", notebooks.first().title)
      assertEquals(10L, notebooks.first().courseId)
      assertEquals(false, notebooks.first().isDeleted)

      val pages = migratedDb.notesDao().getPagesForNotebook(5L)
      assertEquals(1, pages.size)
      assertEquals("Det(A - λI) = 0", pages.first().plainTextCache)

      val decks = migratedDb.studyDao().observeDecks().first()
      assertEquals(1, decks.size)
      assertEquals("Matrix Formulas", decks.first().title)
      assertTrue(decks.first().schedulerEnabled)

      assertTrue(migratedDb.studyDao().observeQuestionBank().first().isEmpty())
      assertTrue(migratedDb.studyDao().observeStudySessions().first().isEmpty())
    } finally {
      migratedDb.close()
      dbFile.delete()
    }
  }
}
