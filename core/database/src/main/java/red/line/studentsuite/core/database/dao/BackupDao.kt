package red.line.studentsuite.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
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
interface BackupDao {
  @Query("SELECT * FROM recent_activities")
  suspend fun getAllRecentActivities(): List<RecentActivityEntity>

  @Query("SELECT * FROM semesters")
  suspend fun getAllSemesters(): List<SemesterEntity>

  @Query("SELECT * FROM courses")
  suspend fun getAllCourses(): List<CourseEntity>

  @Query("SELECT * FROM notes")
  suspend fun getAllNotes(): List<NoteEntity>

  @Query("SELECT * FROM notebook_pages")
  suspend fun getAllNotebookPages(): List<NotebookPageEntity>

  @Query("SELECT * FROM study_tasks")
  suspend fun getAllStudyTasks(): List<StudyTaskEntity>

  @Query("SELECT * FROM study_decks")
  suspend fun getAllStudyDecks(): List<StudyDeckEntity>

  @Query("SELECT * FROM flashcards")
  suspend fun getAllFlashcards(): List<FlashcardEntity>

  @Query("SELECT * FROM flashcard_review_logs")
  suspend fun getAllFlashcardReviewLogs(): List<FlashcardReviewLogEntity>

  @Query("SELECT * FROM question_bank")
  suspend fun getAllQuestions(): List<QuestionBankEntity>

  @Query("SELECT * FROM quiz_attempts")
  suspend fun getAllQuizAttempts(): List<QuizAttemptEntity>

  @Query("SELECT * FROM study_sessions")
  suspend fun getAllStudySessions(): List<StudySessionEntity>

  @Query("SELECT * FROM local_files")
  suspend fun getAllLocalFiles(): List<LocalFileEntity>

  @Query("SELECT * FROM calculation_history")
  suspend fun getAllCalculationHistory(): List<CalculationHistoryEntity>

  @Query("SELECT * FROM class_schedules")
  suspend fun getAllClassSchedules(): List<ClassScheduleEntity>

  @Query("SELECT * FROM exams")
  suspend fun getAllExams(): List<ExamEntity>

  @Query("SELECT * FROM reminders")
  suspend fun getAllReminders(): List<ReminderEntity>

  @Query("DELETE FROM flashcard_review_logs")
  suspend fun clearReviewLogs()

  @Query("DELETE FROM flashcards")
  suspend fun clearFlashcards()

  @Query("DELETE FROM study_decks")
  suspend fun clearDecks()

  @Query("DELETE FROM notebook_pages")
  suspend fun clearNotebookPages()

  @Query("DELETE FROM notes")
  suspend fun clearNotes()

  @Query("DELETE FROM study_tasks")
  suspend fun clearTasks()

  @Query("DELETE FROM question_bank")
  suspend fun clearQuestions()

  @Query("DELETE FROM quiz_attempts")
  suspend fun clearQuizAttempts()

  @Query("DELETE FROM study_sessions")
  suspend fun clearStudySessions()

  @Query("DELETE FROM class_schedules")
  suspend fun clearSchedules()

  @Query("DELETE FROM exams")
  suspend fun clearExams()

  @Query("DELETE FROM courses")
  suspend fun clearCourses()

  @Query("DELETE FROM semesters")
  suspend fun clearSemesters()

  @Query("DELETE FROM reminders")
  suspend fun clearReminders()

  @Query("DELETE FROM calculation_history")
  suspend fun clearCalculationHistory()

  @Query("DELETE FROM local_files")
  suspend fun clearLocalFiles()

  @Query("DELETE FROM recent_activities")
  suspend fun clearRecentActivities()

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSemesters(items: List<SemesterEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertCourses(items: List<CourseEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertNotes(items: List<NoteEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertNotebookPages(items: List<NotebookPageEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertTasks(items: List<StudyTaskEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertDecks(items: List<StudyDeckEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertFlashcards(items: List<FlashcardEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertReviewLogs(items: List<FlashcardReviewLogEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertQuestions(items: List<QuestionBankEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertQuizAttempts(items: List<QuizAttemptEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertStudySessions(items: List<StudySessionEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSchedules(items: List<ClassScheduleEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertExams(items: List<ExamEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertReminders(items: List<ReminderEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertCalculationHistory(items: List<CalculationHistoryEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertLocalFiles(items: List<LocalFileEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertRecentActivities(items: List<RecentActivityEntity>)

  @Transaction
  suspend fun replaceAllData(
    semesters: List<SemesterEntity>,
    courses: List<CourseEntity>,
    notes: List<NoteEntity>,
    notebookPages: List<NotebookPageEntity>,
    studyTasks: List<StudyTaskEntity>,
    studyDecks: List<StudyDeckEntity>,
    flashcards: List<FlashcardEntity>,
    reviewLogs: List<FlashcardReviewLogEntity>,
    questions: List<QuestionBankEntity>,
    quizAttempts: List<QuizAttemptEntity>,
    studySessions: List<StudySessionEntity>,
    schedules: List<ClassScheduleEntity>,
    exams: List<ExamEntity>,
    reminders: List<ReminderEntity>,
    calculationHistory: List<CalculationHistoryEntity>,
    localFiles: List<LocalFileEntity>,
    recentActivities: List<RecentActivityEntity>,
  ) {
    // Delete children before parents to preserve FK integrity
    clearReviewLogs()
    clearFlashcards()
    clearDecks()
    clearNotebookPages()
    clearNotes()
    clearTasks()
    clearQuestions()
    clearQuizAttempts()
    clearStudySessions()
    clearSchedules()
    clearExams()
    clearCourses()
    clearSemesters()
    clearReminders()
    clearCalculationHistory()
    clearLocalFiles()
    clearRecentActivities()

    // Insert parents before children
    insertSemesters(semesters)
    insertCourses(courses)
    insertNotes(notes)
    insertNotebookPages(notebookPages)
    insertTasks(studyTasks)
    insertDecks(studyDecks)
    insertFlashcards(flashcards)
    insertReviewLogs(reviewLogs)
    insertQuestions(questions)
    insertQuizAttempts(quizAttempts)
    insertStudySessions(studySessions)
    insertSchedules(schedules)
    insertExams(exams)
    insertReminders(reminders)
    insertCalculationHistory(calculationHistory)
    insertLocalFiles(localFiles)
    insertRecentActivities(recentActivities)
  }
}
