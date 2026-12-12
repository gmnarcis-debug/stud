package red.line.studentsuite.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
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

@Dao
interface RecentActivityDao {
  @Query("SELECT * FROM recent_activities ORDER BY createdAtMillis DESC LIMIT :limit")
  fun observeRecentActivities(limit: Int = 10): Flow<List<RecentActivityEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertActivity(activity: RecentActivityEntity): Long

  @Query("DELETE FROM recent_activities")
  suspend fun clearAll()
}

@Dao
interface WorkspaceContentDao {
  @Query("SELECT * FROM courses ORDER BY createdAtMillis DESC")
  fun observeCourses(): Flow<List<CourseEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertCourse(course: CourseEntity): Long

  @Query("SELECT * FROM notes WHERE isDeleted = 0 ORDER BY updatedAtMillis DESC")
  fun observeNotes(): Flow<List<NoteEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertNote(note: NoteEntity): Long

  @Query("SELECT * FROM study_tasks ORDER BY dueDateMillis ASC")
  fun observeTasks(): Flow<List<StudyTaskEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertTask(task: StudyTaskEntity): Long

  @Query("SELECT * FROM study_decks ORDER BY lastReviewedMillis DESC")
  fun observeStudyDecks(): Flow<List<StudyDeckEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertStudyDeck(deck: StudyDeckEntity): Long

  @Query("SELECT * FROM local_files ORDER BY updatedAtMillis DESC")
  fun observeLocalFiles(): Flow<List<LocalFileEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertLocalFile(file: LocalFileEntity): Long

  @Query("UPDATE local_files SET name = :newName, relativePath = :newPath, updatedAtMillis = :updatedAtMillis WHERE id = :id")
  suspend fun updateLocalFileMetadata(id: Long, newName: String, newPath: String, updatedAtMillis: Long)

  @Query("DELETE FROM local_files WHERE id = :id")
  suspend fun deleteLocalFileById(id: Long)

  @Query("DELETE FROM local_files WHERE relativePath = :path")
  suspend fun deleteLocalFileByPath(path: String)

  @Query("SELECT COUNT(*) FROM notes WHERE isDeleted = 0")
  fun observeNoteCount(): Flow<Int>

  @Query("SELECT COUNT(*) FROM courses")
  fun observeCourseCount(): Flow<Int>

  @Query("SELECT COUNT(*) FROM study_tasks WHERE isCompleted = 0")
  fun observePendingTaskCount(): Flow<Int>

  @Query("SELECT COUNT(*) FROM local_files")
  fun observeFileCount(): Flow<Int>
}

@Dao
interface CalculatorHistoryDao {
  @Query("SELECT * FROM calculation_history ORDER BY createdAtMillis DESC LIMIT :limit")
  fun observeHistory(limit: Int = 100): Flow<List<CalculationHistoryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertHistory(entry: CalculationHistoryEntity): Long

  @Query("DELETE FROM calculation_history WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM calculation_history")
  suspend fun clearAll()
}

@Dao
interface PlannerDao {
  // Semesters
  @Query("SELECT * FROM semesters ORDER BY isActive DESC, createdAtMillis DESC")
  fun observeSemesters(): Flow<List<SemesterEntity>>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSemesterRow(semester: SemesterEntity): Long

  @Update
  suspend fun updateSemesterRow(semester: SemesterEntity): Int

  /**
   * Insert-or-update WITHOUT delete+insert. OnConflictStrategy.REPLACE would delete the parent row
   * first and cascade-delete every child row (courses, schedules, exams ...).
   */
  @Transaction
  suspend fun insertSemester(semester: SemesterEntity): Long {
    if (semester.id != 0L && updateSemesterRow(semester) > 0) return semester.id
    return insertSemesterRow(semester)
  }

  @Update
  suspend fun updateSemester(semester: SemesterEntity)

  @Query("DELETE FROM semesters WHERE id = :semesterId")
  suspend fun deleteSemesterById(semesterId: Long)

  @Query("UPDATE semesters SET isActive = 0")
  suspend fun clearActiveSemester()

  @Query("UPDATE semesters SET isActive = 1 WHERE id = :semesterId")
  suspend fun markSemesterActive(semesterId: Long)

  @Transaction
  suspend fun setActiveSemester(semesterId: Long) {
    clearActiveSemester()
    markSemesterActive(semesterId)
  }

  // Courses
  @Query("SELECT * FROM courses ORDER BY createdAtMillis DESC")
  fun observeAllCourses(): Flow<List<CourseEntity>>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertCourseRow(course: CourseEntity): Long

  @Update
  suspend fun updateCourseRow(course: CourseEntity): Int

  /** Update in place so schedules/exams (ON DELETE CASCADE) and linked tasks/notes survive edits. */
  @Transaction
  suspend fun upsertCourse(course: CourseEntity): Long {
    if (course.id != 0L && updateCourseRow(course) > 0) return course.id
    return insertCourseRow(course)
  }

  @Query("DELETE FROM courses WHERE id = :courseId")
  suspend fun deleteCourseById(courseId: Long)

  // Class Schedules
  @Query("SELECT * FROM class_schedules ORDER BY dayOfWeek ASC, startMinutes ASC")
  fun observeSchedules(): Flow<List<ClassScheduleEntity>>

  @Query("SELECT * FROM class_schedules WHERE dayOfWeek = :dayOfWeek ORDER BY startMinutes ASC")
  suspend fun getSchedulesForDay(dayOfWeek: Int): List<ClassScheduleEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSchedule(schedule: ClassScheduleEntity): Long

  @Query("DELETE FROM class_schedules WHERE id = :scheduleId")
  suspend fun deleteScheduleById(scheduleId: Long)

  // Tasks & Projects
  @Query("SELECT * FROM study_tasks ORDER BY isCompleted ASC, dueDateMillis ASC")
  fun observeAllTasks(): Flow<List<StudyTaskEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertTask(task: StudyTaskEntity): Long

  @Query("UPDATE study_tasks SET isCompleted = :completed WHERE id = :taskId")
  suspend fun updateTaskCompletion(taskId: Long, completed: Boolean)

  @Query("DELETE FROM study_tasks WHERE id = :taskId")
  suspend fun deleteTaskById(taskId: Long)

  // Exams
  @Query("SELECT * FROM exams ORDER BY examDateMillis ASC, startMinutes ASC")
  fun observeExams(): Flow<List<ExamEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertExam(exam: ExamEntity): Long

  @Query("DELETE FROM exams WHERE id = :examId")
  suspend fun deleteExamById(examId: Long)

  // Reminders
  @Query("SELECT * FROM reminders ORDER BY triggerAtMillis ASC")
  fun observeReminders(): Flow<List<ReminderEntity>>

  @Query("SELECT * FROM reminders WHERE isEnabled = 1 AND triggerAtMillis > :nowMillis ORDER BY triggerAtMillis ASC")
  suspend fun getActiveFutureReminders(nowMillis: Long): List<ReminderEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertReminder(reminder: ReminderEntity): Long

  @Query("UPDATE reminders SET isEnabled = :enabled WHERE id = :reminderId")
  suspend fun updateReminderEnabled(reminderId: Long, enabled: Boolean)

  @Query("DELETE FROM reminders WHERE id = :reminderId")
  suspend fun deleteReminderById(reminderId: Long)

  @Delete
  suspend fun deleteReminder(reminder: ReminderEntity)
}

@Dao
interface NotesDao {
  @Query("SELECT * FROM notes ORDER BY sortOrder ASC, updatedAtMillis DESC")
  fun observeAllNotebooks(): Flow<List<NoteEntity>>

  @Query("SELECT * FROM notes WHERE id = :notebookId")
  suspend fun getNotebookById(notebookId: Long): NoteEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertNotebookRow(notebook: NoteEntity): Long

  @Update
  suspend fun updateNotebookRow(notebook: NoteEntity): Int

  /** Update in place so notebook pages (ON DELETE CASCADE) are not wiped when a notebook is edited. */
  @Transaction
  suspend fun upsertNotebook(notebook: NoteEntity): Long {
    if (notebook.id != 0L && updateNotebookRow(notebook) > 0) return notebook.id
    return insertNotebookRow(notebook)
  }

  @Query("UPDATE notes SET sortOrder = :sortOrder WHERE id = :notebookId")
  suspend fun updateNotebookSortOrder(notebookId: Long, sortOrder: Int)

  @Query("UPDATE notes SET isArchived = :archived, updatedAtMillis = :updatedAt WHERE id = :notebookId")
  suspend fun setNotebookArchived(notebookId: Long, archived: Boolean, updatedAt: Long)

  @Query("UPDATE notes SET isDeleted = 1, deletedAtMillis = :deletedAt WHERE id = :notebookId")
  suspend fun softDeleteNotebook(notebookId: Long, deletedAt: Long)

  @Query("UPDATE notes SET isDeleted = 0, deletedAtMillis = NULL WHERE id = :notebookId")
  suspend fun restoreNotebook(notebookId: Long)

  @Query("DELETE FROM notes WHERE id = :notebookId")
  suspend fun permanentlyDeleteNotebook(notebookId: Long)

  @Query(
    "UPDATE notes SET pageCount = :pageCount, contentPreview = :preview, updatedAtMillis = :updatedAt WHERE id = :notebookId",
  )
  suspend fun updateNotebookStats(notebookId: Long, pageCount: Int, preview: String, updatedAt: Long)

  // Notebook pages
  @Query("SELECT * FROM notebook_pages WHERE notebookId = :notebookId ORDER BY pageOrder ASC, id ASC")
  fun observePagesForNotebook(notebookId: Long): Flow<List<NotebookPageEntity>>

  @Query("SELECT * FROM notebook_pages ORDER BY notebookId ASC, pageOrder ASC, id ASC")
  fun observeAllPages(): Flow<List<NotebookPageEntity>>

  @Query("SELECT * FROM notebook_pages WHERE notebookId = :notebookId ORDER BY pageOrder ASC, id ASC")
  suspend fun getPagesForNotebook(notebookId: Long): List<NotebookPageEntity>

  @Query("SELECT * FROM notebook_pages WHERE id = :pageId")
  suspend fun getPageById(pageId: Long): NotebookPageEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertPage(page: NotebookPageEntity): Long

  @Query("UPDATE notebook_pages SET pageOrder = :order WHERE id = :pageId")
  suspend fun updatePageOrder(pageId: Long, order: Int)

  @Query("DELETE FROM notebook_pages WHERE id = :pageId")
  suspend fun deletePageById(pageId: Long)

  @Query(
    """
    SELECT p.* FROM notebook_pages p
    INNER JOIN notes n ON p.notebookId = n.id
    WHERE n.isDeleted = 0
      AND (n.title LIKE '%' || :query || '%' OR p.title LIKE '%' || :query || '%' OR p.plainTextCache LIKE '%' || :query || '%')
    ORDER BY p.updatedAtMillis DESC
    """,
  )
  suspend fun searchPages(query: String): List<NotebookPageEntity>

  @Transaction
  suspend fun swapNotebookOrder(firstId: Long, firstOrder: Int, secondId: Long, secondOrder: Int) {
    updateNotebookSortOrder(firstId, secondOrder)
    updateNotebookSortOrder(secondId, firstOrder)
  }

  @Transaction
  suspend fun swapPageOrder(firstId: Long, firstOrder: Int, secondId: Long, secondOrder: Int) {
    updatePageOrder(firstId, secondOrder)
    updatePageOrder(secondId, firstOrder)
  }
}

@Dao
interface StudyDao {
  // Decks
  @Query("SELECT * FROM study_decks ORDER BY lastReviewedMillis DESC, createdAtMillis DESC")
  fun observeDecks(): Flow<List<StudyDeckEntity>>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertDeckRow(deck: StudyDeckEntity): Long

  @Update
  suspend fun updateDeckRow(deck: StudyDeckEntity): Int

  /** Update in place so flashcards (ON DELETE CASCADE) are not wiped when a deck is edited. */
  @Transaction
  suspend fun upsertDeck(deck: StudyDeckEntity): Long {
    if (deck.id != 0L && updateDeckRow(deck) > 0) return deck.id
    return insertDeckRow(deck)
  }

  @Query("DELETE FROM study_decks WHERE id = :deckId")
  suspend fun deleteDeckById(deckId: Long)

  @Query("UPDATE study_decks SET cardCount = :count, lastReviewedMillis = :lastReviewed WHERE id = :deckId")
  suspend fun updateDeckMeta(deckId: Long, count: Int, lastReviewed: Long)

  @Query("UPDATE study_decks SET schedulerEnabled = :enabled WHERE id = :deckId")
  suspend fun updateDeckSchedulerEnabled(deckId: Long, enabled: Boolean)

  // Flashcards
  @Query("SELECT * FROM flashcards ORDER BY createdAtMillis ASC")
  fun observeAllFlashcards(): Flow<List<FlashcardEntity>>

  @Query("SELECT * FROM flashcards WHERE deckId = :deckId ORDER BY createdAtMillis ASC")
  suspend fun getFlashcardsForDeck(deckId: Long): List<FlashcardEntity>

  @Query("SELECT * FROM flashcards WHERE id = :cardId")
  suspend fun getFlashcardById(cardId: Long): FlashcardEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertFlashcardRow(card: FlashcardEntity): Long

  @Update
  suspend fun updateFlashcardRow(card: FlashcardEntity): Int

  /** Update in place so the card's review history (ON DELETE CASCADE) is kept on every review. */
  @Transaction
  suspend fun upsertFlashcard(card: FlashcardEntity): Long {
    if (card.id != 0L && updateFlashcardRow(card) > 0) return card.id
    return insertFlashcardRow(card)
  }

  @Query("DELETE FROM flashcards WHERE id = :cardId")
  suspend fun deleteFlashcardById(cardId: Long)

  @Query("SELECT * FROM flashcard_review_logs ORDER BY reviewedAtMillis DESC LIMIT :limit")
  fun observeRecentReviewLogs(limit: Int = 200): Flow<List<FlashcardReviewLogEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertReviewLog(log: FlashcardReviewLogEntity): Long

  // Question bank
  @Query("SELECT * FROM question_bank ORDER BY createdAtMillis DESC")
  fun observeQuestionBank(): Flow<List<QuestionBankEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertQuestion(question: QuestionBankEntity): Long

  @Query("DELETE FROM question_bank WHERE id = :questionId")
  suspend fun deleteQuestionById(questionId: Long)

  // Quiz attempts
  @Query("SELECT * FROM quiz_attempts ORDER BY completedAtMillis DESC")
  fun observeQuizAttempts(): Flow<List<QuizAttemptEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertQuizAttempt(attempt: QuizAttemptEntity): Long

  @Query("DELETE FROM quiz_attempts WHERE id = :attemptId")
  suspend fun deleteQuizAttemptById(attemptId: Long)

  // Study sessions
  @Query("SELECT * FROM study_sessions ORDER BY startedAtMillis DESC")
  fun observeStudySessions(): Flow<List<StudySessionEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertStudySession(session: StudySessionEntity): Long

  @Query("DELETE FROM study_sessions WHERE id = :sessionId")
  suspend fun deleteStudySessionById(sessionId: Long)
}
