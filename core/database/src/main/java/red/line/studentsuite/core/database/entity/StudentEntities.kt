package red.line.studentsuite.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "recent_activities")
data class RecentActivityEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val toolId: String,
  val titleFa: String,
  val titleEn: String,
  val subtitleFa: String,
  val subtitleEn: String,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "semesters")
data class SemesterEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val academicYear: String,
  val termNumber: Int = 1,
  val isActive: Boolean = false,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "courses",
  foreignKeys = [
    ForeignKey(
      entity = SemesterEntity::class,
      parentColumns = ["id"],
      childColumns = ["semesterId"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [Index(value = ["semesterId"])],
)
data class CourseEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val code: String,
  val name: String,
  val instructor: String,
  val credits: Int,
  val semester: String,
  val semesterId: Long? = null,
  val courseType: String = "CORE",
  val colorHex: Long = 0xFF4F46E5L,
  val description: String = "",
  val finalGrade: Double? = null,
  val status: String = "IN_PROGRESS",
  val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "notes",
  foreignKeys = [
    ForeignKey(
      entity = CourseEntity::class,
      parentColumns = ["id"],
      childColumns = ["courseId"],
      onDelete = ForeignKey.SET_NULL,
    ),
    ForeignKey(
      entity = SemesterEntity::class,
      parentColumns = ["id"],
      childColumns = ["semesterId"],
      onDelete = ForeignKey.SET_NULL,
    ),
  ],
  indices = [
    Index(value = ["courseId"]),
    Index(value = ["semesterId"]),
  ],
)
data class NoteEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val courseId: Long? = null,
  val semesterId: Long? = null,
  val title: String,
  val description: String = "",
  val contentPreview: String,
  val pageCount: Int = 1,
  val colorHex: Long = 0xFF4F46E5L,
  val coverImagePath: String? = null,
  val sortOrder: Int = 0,
  val isArchived: Boolean = false,
  val isDeleted: Boolean = false,
  val deletedAtMillis: Long? = null,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "notebook_pages",
  foreignKeys = [
    ForeignKey(
      entity = NoteEntity::class,
      parentColumns = ["id"],
      childColumns = ["notebookId"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [Index(value = ["notebookId"])],
)
data class NotebookPageEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val notebookId: Long,
  val title: String,
  val pageOrder: Int = 0,
  val blocksJson: String = "[]",
  val plainTextCache: String = "",
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "study_tasks",
  foreignKeys = [
    ForeignKey(
      entity = CourseEntity::class,
      parentColumns = ["id"],
      childColumns = ["courseId"],
      onDelete = ForeignKey.SET_NULL,
    ),
  ],
  indices = [Index(value = ["courseId"])],
)
data class StudyTaskEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val courseId: Long? = null,
  val title: String,
  val dueDateMillis: Long,
  val isCompleted: Boolean = false,
  val priority: Int = 1,
  val description: String = "",
  val attachmentUri: String? = null,
  val attachmentName: String? = null,
  val taskType: String = "ASSIGNMENT",
  val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "study_decks",
  foreignKeys = [
    ForeignKey(
      entity = CourseEntity::class,
      parentColumns = ["id"],
      childColumns = ["courseId"],
      onDelete = ForeignKey.SET_NULL,
    ),
  ],
  indices = [Index(value = ["courseId"])],
)
data class StudyDeckEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val courseId: Long? = null,
  val title: String,
  val description: String = "",
  val colorHex: Long = 0xFF7C3AEDL,
  val cardCount: Int = 0,
  val schedulerEnabled: Boolean = true,
  val lastReviewedMillis: Long = System.currentTimeMillis(),
  val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "flashcards",
  foreignKeys = [
    ForeignKey(
      entity = StudyDeckEntity::class,
      parentColumns = ["id"],
      childColumns = ["deckId"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [Index(value = ["deckId"])],
)
data class FlashcardEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val deckId: Long,
  val frontText: String,
  val backText: String,
  val formulaText: String = "",
  val imagePath: String? = null,
  val isDifficult: Boolean = false,
  val isImportant: Boolean = false,
  val intervalDays: Int = 0,
  val easeFactor: Double = 2.5,
  val repetitions: Int = 0,
  val nextReviewAtMillis: Long = 0L,
  val lastReviewedAtMillis: Long? = null,
  val totalReviews: Int = 0,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "flashcard_review_logs",
  foreignKeys = [
    ForeignKey(
      entity = FlashcardEntity::class,
      parentColumns = ["id"],
      childColumns = ["cardId"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [Index(value = ["cardId"])],
)
data class FlashcardReviewLogEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val cardId: Long,
  val rating: String,
  val intervalDaysAssigned: Int,
  val reviewedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "question_bank",
  foreignKeys = [
    ForeignKey(
      entity = CourseEntity::class,
      parentColumns = ["id"],
      childColumns = ["courseId"],
      onDelete = ForeignKey.SET_NULL,
    ),
  ],
  indices = [Index(value = ["courseId"])],
)
data class QuestionBankEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val courseId: Long? = null,
  val topic: String = "",
  val questionType: String = "MULTIPLE_CHOICE",
  val prompt: String,
  val optionsJson: String = "[]",
  val correctAnswer: String,
  val explanation: String = "",
  val difficulty: String = "MEDIUM",
  val points: Double = 1.0,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "quiz_attempts",
  foreignKeys = [
    ForeignKey(
      entity = CourseEntity::class,
      parentColumns = ["id"],
      childColumns = ["courseId"],
      onDelete = ForeignKey.SET_NULL,
    ),
  ],
  indices = [Index(value = ["courseId"])],
)
data class QuizAttemptEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val courseId: Long? = null,
  val title: String,
  val totalQuestions: Int,
  val correctCount: Int,
  val earnedPoints: Double,
  val maxPoints: Double,
  val scorePercentage: Double,
  val durationSeconds: Int,
  val answersJson: String = "[]",
  val completedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "study_sessions",
  foreignKeys = [
    ForeignKey(
      entity = CourseEntity::class,
      parentColumns = ["id"],
      childColumns = ["courseId"],
      onDelete = ForeignKey.SET_NULL,
    ),
  ],
  indices = [Index(value = ["courseId"])],
)
data class StudySessionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val courseId: Long? = null,
  val topic: String,
  val goal: String = "",
  val plannedMinutes: Int = 25,
  val actualMinutes: Int = 0,
  val notes: String = "",
  val isCompleted: Boolean = false,
  val startedAtMillis: Long = System.currentTimeMillis(),
  val completedAtMillis: Long? = null,
)

@Entity(tableName = "local_files")
data class LocalFileEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val folder: String,
  val mimeType: String,
  val sizeBytes: Long,
  val relativePath: String,
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "calculation_history")
data class CalculationHistoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val expression: String,
  val result: String,
  val angleUnit: String = "DEG",
  val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "class_schedules",
  foreignKeys = [
    ForeignKey(
      entity = CourseEntity::class,
      parentColumns = ["id"],
      childColumns = ["courseId"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [Index(value = ["courseId"])],
)
data class ClassScheduleEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val courseId: Long? = null,
  val courseName: String,
  val instructor: String,
  val location: String,
  val dayOfWeek: Int,
  val startMinutes: Int,
  val endMinutes: Int,
  val colorHex: Long = 0xFF4F46E5L,
)

@Entity(
  tableName = "exams",
  foreignKeys = [
    ForeignKey(
      entity = CourseEntity::class,
      parentColumns = ["id"],
      childColumns = ["courseId"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [Index(value = ["courseId"])],
)
data class ExamEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val courseId: Long? = null,
  val courseName: String,
  val examDateMillis: Long,
  val startMinutes: Int,
  val location: String,
  val description: String = "",
  val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "reminders")
data class ReminderEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val title: String,
  val notes: String = "",
  val category: String = "PERSONAL",
  val triggerAtMillis: Long,
  val referenceId: Long? = null,
  val isEnabled: Boolean = true,
  val useExactAlarm: Boolean = false,
  val workRequestTag: String = "",
  val createdAtMillis: Long = System.currentTimeMillis(),
)
