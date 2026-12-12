package red.line.studentsuite.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import red.line.studentsuite.core.database.dao.BackupDao
import red.line.studentsuite.core.database.dao.CalculatorHistoryDao
import red.line.studentsuite.core.database.dao.NotesDao
import red.line.studentsuite.core.database.dao.PlannerDao
import red.line.studentsuite.core.database.dao.RecentActivityDao
import red.line.studentsuite.core.database.dao.StudyDao
import red.line.studentsuite.core.database.dao.WorkspaceContentDao
import red.line.studentsuite.core.database.entity.CalculationHistoryEntity
import red.line.studentsuite.core.database.entity.ClassScheduleEntity
import red.line.studentsuite.core.database.entity.CourseEntity
import red.line.studentsuite.core.database.entity.ExamEntity
import red.line.studentsuite.core.database.entity.FlashcardEntity
import red.line.studentsuite.core.database.entity.FlashcardReviewLogEntity
import red.line.studentsuite.core.database.entity.LocalFileEntity
import red.line.studentsuite.core.database.entity.NoteEntity
import red.line.studentsuite.core.database.entity.NotebookPageEntity
import red.line.studentsuite.core.database.entity.QuestionBankEntity
import red.line.studentsuite.core.database.entity.QuizAttemptEntity
import red.line.studentsuite.core.database.entity.RecentActivityEntity
import red.line.studentsuite.core.database.entity.ReminderEntity
import red.line.studentsuite.core.database.entity.SemesterEntity
import red.line.studentsuite.core.database.entity.StudyDeckEntity
import red.line.studentsuite.core.database.entity.StudySessionEntity
import red.line.studentsuite.core.database.entity.StudyTaskEntity

@Database(
  entities = [
    RecentActivityEntity::class,
    SemesterEntity::class,
    CourseEntity::class,
    NoteEntity::class,
    NotebookPageEntity::class,
    StudyTaskEntity::class,
    StudyDeckEntity::class,
    FlashcardEntity::class,
    FlashcardReviewLogEntity::class,
    QuestionBankEntity::class,
    QuizAttemptEntity::class,
    StudySessionEntity::class,
    LocalFileEntity::class,
    CalculationHistoryEntity::class,
    ClassScheduleEntity::class,
    ExamEntity::class,
    ReminderEntity::class,
  ],
  version = 3,
  exportSchema = false,
)
abstract class StudentSuiteDatabase : RoomDatabase() {
  abstract fun recentActivityDao(): RecentActivityDao

  abstract fun workspaceContentDao(): WorkspaceContentDao

  abstract fun calculatorHistoryDao(): CalculatorHistoryDao

  abstract fun plannerDao(): PlannerDao

  abstract fun notesDao(): NotesDao

  abstract fun studyDao(): StudyDao

  abstract fun backupDao(): BackupDao

  companion object {
    const val DATABASE_NAME = "student_suite_local.db"

    val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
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

        db.execSQL(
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

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `courses_new` (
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
        db.execSQL(
          """
          INSERT INTO `courses_new` (
            `id`, `code`, `name`, `instructor`, `credits`, `semester`,
            `semesterId`, `courseType`, `colorHex`, `description`, `finalGrade`, `status`, `createdAtMillis`
          )
          SELECT
            `id`, `code`, `name`, `instructor`, `credits`, `semester`,
            NULL, 'CORE', 4283385317, '', NULL, 'IN_PROGRESS', `createdAtMillis`
          FROM `courses`
          """.trimIndent(),
        )
        db.execSQL("DROP TABLE `courses`")
        db.execSQL("ALTER TABLE `courses_new` RENAME TO `courses`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_courses_semesterId` ON `courses` (`semesterId`)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `study_tasks_new` (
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
        db.execSQL(
          """
          INSERT INTO `study_tasks_new` (
            `id`, `courseId`, `title`, `dueDateMillis`, `isCompleted`, `priority`,
            `description`, `attachmentUri`, `attachmentName`, `taskType`, `createdAtMillis`
          )
          SELECT
            `id`, `courseId`, `title`, `dueDateMillis`, `isCompleted`, `priority`,
            '', NULL, NULL, 'ASSIGNMENT', `dueDateMillis`
          FROM `study_tasks`
          """.trimIndent(),
        )
        db.execSQL("DROP TABLE `study_tasks`")
        db.execSQL("ALTER TABLE `study_tasks_new` RENAME TO `study_tasks`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_study_tasks_courseId` ON `study_tasks` (`courseId`)")

        db.execSQL(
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
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_class_schedules_courseId` ON `class_schedules` (`courseId`)")

        db.execSQL(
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
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_exams_courseId` ON `exams` (`courseId`)")

        db.execSQL(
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
      }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
      override fun migrate(db: SupportSQLiteDatabase) {
        // 1. Non-destructive upgrade of `notes` with foreign keys + archive/trash + metadata
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `notes_new` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `courseId` INTEGER,
            `semesterId` INTEGER,
            `title` TEXT NOT NULL,
            `description` TEXT NOT NULL,
            `contentPreview` TEXT NOT NULL,
            `pageCount` INTEGER NOT NULL,
            `colorHex` INTEGER NOT NULL,
            `coverImagePath` TEXT,
            `sortOrder` INTEGER NOT NULL,
            `isArchived` INTEGER NOT NULL,
            `isDeleted` INTEGER NOT NULL,
            `deletedAtMillis` INTEGER,
            `createdAtMillis` INTEGER NOT NULL,
            `updatedAtMillis` INTEGER NOT NULL,
            FOREIGN KEY(`courseId`) REFERENCES `courses`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
            FOREIGN KEY(`semesterId`) REFERENCES `semesters`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
          )
          """.trimIndent(),
        )
        db.execSQL(
          """
          INSERT INTO `notes_new` (
            `id`, `courseId`, `semesterId`, `title`, `description`, `contentPreview`, `pageCount`,
            `colorHex`, `coverImagePath`, `sortOrder`, `isArchived`, `isDeleted`, `deletedAtMillis`,
            `createdAtMillis`, `updatedAtMillis`
          )
          SELECT
            `id`,
            CASE WHEN `courseId` IN (SELECT `id` FROM `courses`) THEN `courseId` ELSE NULL END,
            NULL,
            `title`,
            '',
            `contentPreview`,
            `pageCount`,
            4283385317,
            NULL,
            `id`,
            0,
            0,
            NULL,
            `updatedAtMillis`,
            `updatedAtMillis`
          FROM `notes`
          """.trimIndent(),
        )
        db.execSQL("DROP TABLE `notes`")
        db.execSQL("ALTER TABLE `notes_new` RENAME TO `notes`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_courseId` ON `notes` (`courseId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_semesterId` ON `notes` (`semesterId`)")

        // 2. Create `notebook_pages` and seed page 1 for any existing legacy note
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `notebook_pages` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `notebookId` INTEGER NOT NULL,
            `title` TEXT NOT NULL,
            `pageOrder` INTEGER NOT NULL,
            `blocksJson` TEXT NOT NULL,
            `plainTextCache` TEXT NOT NULL,
            `updatedAtMillis` INTEGER NOT NULL,
            FOREIGN KEY(`notebookId`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_notebook_pages_notebookId` ON `notebook_pages` (`notebookId`)")
        db.execSQL(
          """
          INSERT INTO `notebook_pages` (`notebookId`, `title`, `pageOrder`, `blocksJson`, `plainTextCache`, `updatedAtMillis`)
          SELECT `id`, `title`, 0, '[]', `contentPreview`, `updatedAtMillis` FROM `notes`
          """.trimIndent(),
        )

        // 3. Non-destructive upgrade of `study_decks`
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `study_decks_new` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `courseId` INTEGER,
            `title` TEXT NOT NULL,
            `description` TEXT NOT NULL,
            `colorHex` INTEGER NOT NULL,
            `cardCount` INTEGER NOT NULL,
            `schedulerEnabled` INTEGER NOT NULL,
            `lastReviewedMillis` INTEGER NOT NULL,
            `createdAtMillis` INTEGER NOT NULL,
            FOREIGN KEY(`courseId`) REFERENCES `courses`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
          )
          """.trimIndent(),
        )
        db.execSQL(
          """
          INSERT INTO `study_decks_new` (
            `id`, `courseId`, `title`, `description`, `colorHex`, `cardCount`,
            `schedulerEnabled`, `lastReviewedMillis`, `createdAtMillis`
          )
          SELECT
            `id`,
            CASE WHEN `courseId` IN (SELECT `id` FROM `courses`) THEN `courseId` ELSE NULL END,
            `title`,
            '',
            4286331885,
            `cardCount`,
            1,
            `lastReviewedMillis`,
            `lastReviewedMillis`
          FROM `study_decks`
          """.trimIndent(),
        )
        db.execSQL("DROP TABLE `study_decks`")
        db.execSQL("ALTER TABLE `study_decks_new` RENAME TO `study_decks`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_study_decks_courseId` ON `study_decks` (`courseId`)")

        // 4. Flashcards & review logs
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `flashcards` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `deckId` INTEGER NOT NULL,
            `frontText` TEXT NOT NULL,
            `backText` TEXT NOT NULL,
            `formulaText` TEXT NOT NULL,
            `imagePath` TEXT,
            `isDifficult` INTEGER NOT NULL,
            `isImportant` INTEGER NOT NULL,
            `intervalDays` INTEGER NOT NULL,
            `easeFactor` REAL NOT NULL,
            `repetitions` INTEGER NOT NULL,
            `nextReviewAtMillis` INTEGER NOT NULL,
            `lastReviewedAtMillis` INTEGER,
            `totalReviews` INTEGER NOT NULL,
            `createdAtMillis` INTEGER NOT NULL,
            FOREIGN KEY(`deckId`) REFERENCES `study_decks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_flashcards_deckId` ON `flashcards` (`deckId`)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `flashcard_review_logs` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `cardId` INTEGER NOT NULL,
            `rating` TEXT NOT NULL,
            `intervalDaysAssigned` INTEGER NOT NULL,
            `reviewedAtMillis` INTEGER NOT NULL,
            FOREIGN KEY(`cardId`) REFERENCES `flashcards`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_flashcard_review_logs_cardId` ON `flashcard_review_logs` (`cardId`)")

        // 5. Question bank & quiz attempts
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `question_bank` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `courseId` INTEGER,
            `topic` TEXT NOT NULL,
            `questionType` TEXT NOT NULL,
            `prompt` TEXT NOT NULL,
            `optionsJson` TEXT NOT NULL,
            `correctAnswer` TEXT NOT NULL,
            `explanation` TEXT NOT NULL,
            `difficulty` TEXT NOT NULL,
            `points` REAL NOT NULL,
            `createdAtMillis` INTEGER NOT NULL,
            FOREIGN KEY(`courseId`) REFERENCES `courses`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_question_bank_courseId` ON `question_bank` (`courseId`)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `quiz_attempts` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `courseId` INTEGER,
            `title` TEXT NOT NULL,
            `totalQuestions` INTEGER NOT NULL,
            `correctCount` INTEGER NOT NULL,
            `earnedPoints` REAL NOT NULL,
            `maxPoints` REAL NOT NULL,
            `scorePercentage` REAL NOT NULL,
            `durationSeconds` INTEGER NOT NULL,
            `answersJson` TEXT NOT NULL,
            `completedAtMillis` INTEGER NOT NULL,
            FOREIGN KEY(`courseId`) REFERENCES `courses`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_quiz_attempts_courseId` ON `quiz_attempts` (`courseId`)")

        // 6. Study sessions
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `study_sessions` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `courseId` INTEGER,
            `topic` TEXT NOT NULL,
            `goal` TEXT NOT NULL,
            `plannedMinutes` INTEGER NOT NULL,
            `actualMinutes` INTEGER NOT NULL,
            `notes` TEXT NOT NULL,
            `isCompleted` INTEGER NOT NULL,
            `startedAtMillis` INTEGER NOT NULL,
            `completedAtMillis` INTEGER,
            FOREIGN KEY(`courseId`) REFERENCES `courses`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_study_sessions_courseId` ON `study_sessions` (`courseId`)")
      }
    }

    fun create(context: Context): StudentSuiteDatabase =
      Room.databaseBuilder(
        context.applicationContext,
        StudentSuiteDatabase::class.java,
        DATABASE_NAME,
      )
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
        .build()
  }
}
