package red.line.studentsuite.feature.study.domain

import android.net.Uri
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppResult

enum class ReviewRating(
  val label: LocalizedText,
  val quality: Int,
) {
  AGAIN(LocalizedText("دوباره", "Again"), 0),
  HARD(LocalizedText("سخت", "Hard"), 3),
  MEDIUM(LocalizedText("متوسط", "Medium"), 4),
  EASY(LocalizedText("آسان", "Easy"), 5),
}

enum class CardFilterMode(val label: LocalizedText) {
  ALL(LocalizedText("همه کارت‌ها", "All Cards")),
  DUE(LocalizedText("موعد مرور", "Due Now")),
  DIFFICULT(LocalizedText("سخت‌ها", "Difficult")),
  IMPORTANT(LocalizedText("مهم‌ها", "Important")),
}

data class SpacedRepetitionConfig(
  val againDelayMinutes: Int = 10,
  val hardIntervalDays: Int = 1,
  val mediumIntervalDays: Int = 3,
  val easyIntervalDays: Int = 6,
  val easyBonusMultiplier: Double = 1.3,
)

data class FlashcardDeckItem(
  val id: Long = 0L,
  val courseId: Long? = null,
  val title: String,
  val description: String = "",
  val colorHex: Long = 0xFF7C3AEDL,
  val cardCount: Int = 0,
  val schedulerEnabled: Boolean = true,
  val lastReviewedMillis: Long = System.currentTimeMillis(),
  val createdAtMillis: Long = System.currentTimeMillis(),
)

data class FlashcardItem(
  val id: Long = 0L,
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
) {
  fun isDue(nowMillis: Long): Boolean = nextReviewAtMillis <= nowMillis
}

data class ReviewLogItem(
  val id: Long = 0L,
  val cardId: Long,
  val rating: ReviewRating,
  val intervalDaysAssigned: Int,
  val reviewedAtMillis: Long = System.currentTimeMillis(),
)

enum class QuestionType(val label: LocalizedText) {
  MULTIPLE_CHOICE(LocalizedText("تستی چهارگزینه‌ای", "Multiple Choice")),
  TRUE_FALSE(LocalizedText("صحیح / غلط", "True / False")),
  SHORT_ANSWER(LocalizedText("تشریحی کوتاه", "Short Answer")),
  ESSAY(LocalizedText("تشریحی کامل", "Essay")),
  FILL_IN_BLANK(LocalizedText("جای‌خالی", "Fill in the Blank")),
}

enum class QuestionDifficulty(val label: LocalizedText) {
  EASY(LocalizedText("ساده", "Easy")),
  MEDIUM(LocalizedText("متوسط", "Medium")),
  HARD(LocalizedText("سخت", "Hard")),
}

data class QuestionItem(
  val id: Long = 0L,
  val courseId: Long? = null,
  val topic: String = "",
  val questionType: QuestionType = QuestionType.MULTIPLE_CHOICE,
  val prompt: String,
  val options: List<String> = emptyList(),
  val correctAnswer: String,
  val explanation: String = "",
  val difficulty: QuestionDifficulty = QuestionDifficulty.MEDIUM,
  val points: Double = 1.0,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

data class QuizConfig(
  val title: String = "",
  val courseId: Long? = null,
  val topicFilter: String = "",
  val difficultyFilter: QuestionDifficulty? = null,
  val questionCount: Int = 10,
  val randomize: Boolean = true,
  val timeLimitMinutes: Int = 10,
)

@Serializable
data class QuizAnswerRecord(
  val questionId: Long,
  val questionType: String,
  val prompt: String,
  val options: List<String> = emptyList(),
  val userAnswer: String,
  val correctAnswer: String,
  val explanation: String = "",
  val maxPoints: Double,
  val earnedPoints: Double,
  val isCorrect: Boolean,
  val needsSelfReview: Boolean = false,
)

data class QuizAttemptItem(
  val id: Long = 0L,
  val courseId: Long? = null,
  val title: String,
  val totalQuestions: Int,
  val correctCount: Int,
  val earnedPoints: Double,
  val maxPoints: Double,
  val scorePercentage: Double,
  val durationSeconds: Int,
  val answers: List<QuizAnswerRecord> = emptyList(),
  val completedAtMillis: Long = System.currentTimeMillis(),
)

data class StudySessionItem(
  val id: Long = 0L,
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

data class StudyCourseRef(
  val id: Long,
  val name: String,
  val code: String,
  val colorHex: Long = 0xFF4F46E5L,
)

data class DailyStudyPoint(
  val dayOffsetFromToday: Int,
  val dayLabel: LocalizedText,
  val minutes: Int,
)

data class CourseStudySummary(
  val courseId: Long?,
  val courseName: LocalizedText,
  val colorHex: Long,
  val totalMinutes: Int,
  val completedSessions: Int,
  val shareFraction: Float,
)

data class StudyAnalyticsSummary(
  val todayMinutes: Int = 0,
  val weeklyTotalMinutes: Int = 0,
  val dailyGoalMinutes: Int = 120,
  val dailyGoalProgress: Float = 0f,
  val completedSessionsCount: Int = 0,
  val dueCardsCount: Int = 0,
  val quizAveragePercentage: Double = 0.0,
  val weeklySeries: List<DailyStudyPoint> = emptyList(),
  val courseBreakdown: List<CourseStudySummary> = emptyList(),
)

data class StudySnapshot(
  val decks: List<FlashcardDeckItem> = emptyList(),
  val flashcards: List<FlashcardItem> = emptyList(),
  val reviewLogs: List<ReviewLogItem> = emptyList(),
  val questions: List<QuestionItem> = emptyList(),
  val quizAttempts: List<QuizAttemptItem> = emptyList(),
  val studySessions: List<StudySessionItem> = emptyList(),
  val courses: List<StudyCourseRef> = emptyList(),
)

/**
 * Decoupled bridge reusing Phase 2's WorkManager + Room Reminder pipeline without creating a parallel scheduler.
 */
interface StudyReminderScheduler {
  suspend fun scheduleStudySessionReminder(
    title: String,
    notes: String,
    triggerAtMillis: Long,
    sessionId: Long? = null,
  ): Long
}

interface StudyRepository {
  fun observeStudySnapshot(): Flow<StudySnapshot>

  // Decks & Flashcards
  suspend fun saveDeck(deck: FlashcardDeckItem): Long
  suspend fun setDeckSchedulerEnabled(deckId: Long, enabled: Boolean)
  suspend fun deleteDeck(deckId: Long)
  suspend fun saveFlashcard(card: FlashcardItem): Long
  suspend fun toggleCardFlags(cardId: Long, isDifficult: Boolean, isImportant: Boolean)
  suspend fun deleteFlashcard(card: FlashcardItem)
  suspend fun reviewFlashcard(
    card: FlashcardItem,
    rating: ReviewRating,
    useSpacedRepetition: Boolean,
    config: SpacedRepetitionConfig = SpacedRepetitionConfig(),
    nowMillis: Long = System.currentTimeMillis(),
  ): FlashcardItem
  suspend fun importCardImageFromUri(uri: Uri): AppResult<String>

  // Question Bank & Quizzes
  suspend fun saveQuestion(question: QuestionItem): Long
  suspend fun deleteQuestion(questionId: Long)
  suspend fun saveQuizAttempt(attempt: QuizAttemptItem): Long
  suspend fun deleteQuizAttempt(attemptId: Long)

  // Study Sessions
  suspend fun saveStudySession(session: StudySessionItem): Long
  suspend fun deleteStudySession(sessionId: Long)
}
