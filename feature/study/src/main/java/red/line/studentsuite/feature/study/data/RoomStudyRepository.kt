package red.line.studentsuite.feature.study.data

import android.net.Uri
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import red.line.studentsuite.core.common.dispatchers.AppDispatchers
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.database.dao.PlannerDao
import red.line.studentsuite.core.database.dao.StudyDao
import red.line.studentsuite.core.database.entity.FlashcardEntity
import red.line.studentsuite.core.database.entity.FlashcardReviewLogEntity
import red.line.studentsuite.core.database.entity.QuestionBankEntity
import red.line.studentsuite.core.database.entity.QuizAttemptEntity
import red.line.studentsuite.core.database.entity.StudyDeckEntity
import red.line.studentsuite.core.database.entity.StudySessionEntity
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager
import red.line.studentsuite.core.storage.workspace.WorkspaceFolder
import red.line.studentsuite.feature.study.domain.FlashcardDeckItem
import red.line.studentsuite.feature.study.domain.FlashcardItem
import red.line.studentsuite.feature.study.domain.QuestionDifficulty
import red.line.studentsuite.feature.study.domain.QuestionItem
import red.line.studentsuite.feature.study.domain.QuestionType
import red.line.studentsuite.feature.study.domain.QuizAttemptItem
import red.line.studentsuite.feature.study.domain.QuizEngine
import red.line.studentsuite.feature.study.domain.ReviewLogItem
import red.line.studentsuite.feature.study.domain.ReviewRating
import red.line.studentsuite.feature.study.domain.SpacedRepetitionConfig
import red.line.studentsuite.feature.study.domain.SpacedRepetitionEngine
import red.line.studentsuite.feature.study.domain.StudyCourseRef
import red.line.studentsuite.feature.study.domain.StudyRepository
import red.line.studentsuite.feature.study.domain.StudySessionItem
import red.line.studentsuite.feature.study.domain.StudySnapshot

class RoomStudyRepository(
  private val studyDao: StudyDao,
  private val plannerDao: PlannerDao,
  private val workspaceManager: LocalWorkspaceManager,
  private val dispatchers: AppDispatchers = AppDispatchers(),
) : StudyRepository {

  private val baseStudyFlow = combine(
    studyDao.observeDecks(),
    studyDao.observeAllFlashcards(),
    studyDao.observeRecentReviewLogs(),
  ) { decks, cards, logs ->
    Triple(decks, cards, logs)
  }

  private val quizAndSessionsFlow = combine(
    studyDao.observeQuestionBank(),
    studyDao.observeQuizAttempts(),
    studyDao.observeStudySessions(),
    plannerDao.observeAllCourses(),
  ) { questions, attempts, sessions, courses ->
    StudyAuxBundle(questions, attempts, sessions, courses)
  }

  override fun observeStudySnapshot(): Flow<StudySnapshot> =
    combine(baseStudyFlow, quizAndSessionsFlow) { (decks, cards, logs), aux ->
      StudySnapshot(
        decks = decks.map { it.toDomain() },
        flashcards = cards.map { it.toDomain() },
        reviewLogs = logs.map { it.toDomain() },
        questions = aux.questions.map { it.toDomain() },
        quizAttempts = aux.attempts.map { it.toDomain() },
        studySessions = aux.sessions.map { it.toDomain() },
        courses = aux.courses.map { StudyCourseRef(id = it.id, name = it.name, code = it.code, colorHex = it.colorHex) },
      )
    }.flowOn(dispatchers.io)

  override suspend fun saveDeck(deck: FlashcardDeckItem): Long = withContext(dispatchers.io) {
    val count = if (deck.id > 0) studyDao.getFlashcardsForDeck(deck.id).size else deck.cardCount
    studyDao.upsertDeck(
      StudyDeckEntity(
        id = deck.id,
        courseId = deck.courseId,
        title = deck.title.trim(),
        description = deck.description.trim(),
        colorHex = deck.colorHex,
        cardCount = count,
        schedulerEnabled = deck.schedulerEnabled,
        lastReviewedMillis = deck.lastReviewedMillis,
        createdAtMillis = deck.createdAtMillis,
      ),
    )
  }

  override suspend fun setDeckSchedulerEnabled(deckId: Long, enabled: Boolean) = withContext(dispatchers.io) {
    studyDao.updateDeckSchedulerEnabled(deckId = deckId, enabled = enabled)
  }

  override suspend fun deleteDeck(deckId: Long) = withContext(dispatchers.io) {
    val cards = studyDao.getFlashcardsForDeck(deckId)
    cards.forEach { card ->
      workspaceManager.deleteMediaFileIfManaged(card.imagePath)
    }
    studyDao.deleteDeckById(deckId)
  }

  override suspend fun saveFlashcard(card: FlashcardItem): Long = withContext(dispatchers.io) {
    val existing = if (card.id > 0L) studyDao.getFlashcardById(card.id) else null
    if (existing != null && existing.imagePath != card.imagePath) {
      workspaceManager.deleteMediaFileIfManaged(existing.imagePath)
    }
    val id = studyDao.upsertFlashcard(card.toEntity())
    val deckCards = studyDao.getFlashcardsForDeck(card.deckId)
    studyDao.updateDeckMeta(
      deckId = card.deckId,
      count = deckCards.size,
      lastReviewed = System.currentTimeMillis(),
    )
    id
  }

  override suspend fun toggleCardFlags(cardId: Long, isDifficult: Boolean, isImportant: Boolean) =
    withContext(dispatchers.io) {
      val existing = studyDao.getFlashcardById(cardId) ?: return@withContext
      studyDao.upsertFlashcard(existing.copy(isDifficult = isDifficult, isImportant = isImportant))
      Unit
    }

  override suspend fun deleteFlashcard(card: FlashcardItem) = withContext(dispatchers.io) {
    workspaceManager.deleteMediaFileIfManaged(card.imagePath)
    studyDao.deleteFlashcardById(card.id)
    val deckCards = studyDao.getFlashcardsForDeck(card.deckId)
    studyDao.updateDeckMeta(
      deckId = card.deckId,
      count = deckCards.size,
      lastReviewed = System.currentTimeMillis(),
    )
  }

  override suspend fun reviewFlashcard(
    card: FlashcardItem,
    rating: ReviewRating,
    useSpacedRepetition: Boolean,
    config: SpacedRepetitionConfig,
    nowMillis: Long,
  ): FlashcardItem = withContext(dispatchers.io) {
    val updated = if (useSpacedRepetition) {
      SpacedRepetitionEngine.computeNextReview(
        card = card,
        rating = rating,
        config = config,
        nowMillis = nowMillis,
      )
    } else {
      SpacedRepetitionEngine.recordManualReview(
        card = card,
        nowMillis = nowMillis,
      )
    }
    studyDao.upsertFlashcard(updated.toEntity())
    studyDao.insertReviewLog(
      FlashcardReviewLogEntity(
        cardId = card.id,
        rating = rating.name,
        intervalDaysAssigned = if (useSpacedRepetition) updated.intervalDays else 0,
        reviewedAtMillis = nowMillis,
      ),
    )
    val deckCards = studyDao.getFlashcardsForDeck(card.deckId)
    studyDao.updateDeckMeta(
      deckId = card.deckId,
      count = deckCards.size,
      lastReviewed = nowMillis,
    )
    updated
  }

  override suspend fun importCardImageFromUri(uri: Uri): AppResult<String> =
    workspaceManager.importUriToMediaFile(uri = uri, folder = WorkspaceFolder.STUDY)

  override suspend fun saveQuestion(question: QuestionItem): Long = withContext(dispatchers.io) {
    studyDao.upsertQuestion(
      QuestionBankEntity(
        id = question.id,
        courseId = question.courseId,
        topic = question.topic.trim(),
        questionType = question.questionType.name,
        prompt = question.prompt.trim(),
        optionsJson = QuizEngine.encodeOptions(question.options),
        correctAnswer = question.correctAnswer.trim(),
        explanation = question.explanation.trim(),
        difficulty = question.difficulty.name,
        points = question.points.coerceAtLeast(0.5),
        createdAtMillis = question.createdAtMillis,
      ),
    )
  }

  override suspend fun deleteQuestion(questionId: Long) = withContext(dispatchers.io) {
    studyDao.deleteQuestionById(questionId)
  }

  override suspend fun saveQuizAttempt(attempt: QuizAttemptItem): Long = withContext(dispatchers.io) {
    studyDao.insertQuizAttempt(
      QuizAttemptEntity(
        id = attempt.id,
        courseId = attempt.courseId,
        title = attempt.title,
        totalQuestions = attempt.totalQuestions,
        correctCount = attempt.correctCount,
        earnedPoints = attempt.earnedPoints,
        maxPoints = attempt.maxPoints,
        scorePercentage = attempt.scorePercentage,
        durationSeconds = attempt.durationSeconds,
        answersJson = QuizEngine.encodeAnswerRecords(attempt.answers),
        completedAtMillis = attempt.completedAtMillis,
      ),
    )
  }

  override suspend fun deleteQuizAttempt(attemptId: Long) = withContext(dispatchers.io) {
    studyDao.deleteQuizAttemptById(attemptId)
  }

  override suspend fun saveStudySession(session: StudySessionItem): Long = withContext(dispatchers.io) {
    studyDao.upsertStudySession(
      StudySessionEntity(
        id = session.id,
        courseId = session.courseId,
        topic = session.topic.trim(),
        goal = session.goal.trim(),
        plannedMinutes = session.plannedMinutes.coerceIn(1, 600),
        actualMinutes = session.actualMinutes.coerceIn(0, 600),
        notes = session.notes.trim(),
        isCompleted = session.isCompleted,
        startedAtMillis = session.startedAtMillis,
        completedAtMillis = session.completedAtMillis,
      ),
    )
  }

  override suspend fun deleteStudySession(sessionId: Long) = withContext(dispatchers.io) {
    studyDao.deleteStudySessionById(sessionId)
  }

  private data class StudyAuxBundle(
    val questions: List<QuestionBankEntity>,
    val attempts: List<QuizAttemptEntity>,
    val sessions: List<StudySessionEntity>,
    val courses: List<red.line.studentsuite.core.database.entity.CourseEntity>,
  )
}

private fun StudyDeckEntity.toDomain() = FlashcardDeckItem(
  id = id,
  courseId = courseId,
  title = title,
  description = description,
  colorHex = colorHex,
  cardCount = cardCount,
  schedulerEnabled = schedulerEnabled,
  lastReviewedMillis = lastReviewedMillis,
  createdAtMillis = createdAtMillis,
)

private fun FlashcardEntity.toDomain() = FlashcardItem(
  id = id,
  deckId = deckId,
  frontText = frontText,
  backText = backText,
  formulaText = formulaText,
  imagePath = imagePath,
  isDifficult = isDifficult,
  isImportant = isImportant,
  intervalDays = intervalDays,
  easeFactor = easeFactor,
  repetitions = repetitions,
  nextReviewAtMillis = nextReviewAtMillis,
  lastReviewedAtMillis = lastReviewedAtMillis,
  totalReviews = totalReviews,
  createdAtMillis = createdAtMillis,
)

private fun FlashcardItem.toEntity() = FlashcardEntity(
  id = id,
  deckId = deckId,
  frontText = frontText.trim(),
  backText = backText.trim(),
  formulaText = formulaText.trim(),
  imagePath = imagePath,
  isDifficult = isDifficult,
  isImportant = isImportant,
  intervalDays = intervalDays,
  easeFactor = easeFactor,
  repetitions = repetitions,
  nextReviewAtMillis = nextReviewAtMillis,
  lastReviewedAtMillis = lastReviewedAtMillis,
  totalReviews = totalReviews,
  createdAtMillis = createdAtMillis,
)

private fun FlashcardReviewLogEntity.toDomain() = ReviewLogItem(
  id = id,
  cardId = cardId,
  rating = ReviewRating.entries.firstOrNull { it.name == rating } ?: ReviewRating.MEDIUM,
  intervalDaysAssigned = intervalDaysAssigned,
  reviewedAtMillis = reviewedAtMillis,
)

private fun QuestionBankEntity.toDomain() = QuestionItem(
  id = id,
  courseId = courseId,
  topic = topic,
  questionType = QuestionType.entries.firstOrNull { it.name == questionType } ?: QuestionType.MULTIPLE_CHOICE,
  prompt = prompt,
  options = QuizEngine.decodeOptions(optionsJson),
  correctAnswer = correctAnswer,
  explanation = explanation,
  difficulty = QuestionDifficulty.entries.firstOrNull { it.name == difficulty } ?: QuestionDifficulty.MEDIUM,
  points = points,
  createdAtMillis = createdAtMillis,
)

private fun QuizAttemptEntity.toDomain() = QuizAttemptItem(
  id = id,
  courseId = courseId,
  title = title,
  totalQuestions = totalQuestions,
  correctCount = correctCount,
  earnedPoints = earnedPoints,
  maxPoints = maxPoints,
  scorePercentage = scorePercentage,
  durationSeconds = durationSeconds,
  answers = QuizEngine.decodeAnswerRecords(answersJson),
  completedAtMillis = completedAtMillis,
)

private fun StudySessionEntity.toDomain() = StudySessionItem(
  id = id,
  courseId = courseId,
  topic = topic,
  goal = goal,
  plannedMinutes = plannedMinutes,
  actualMinutes = actualMinutes,
  notes = notes,
  isCompleted = isCompleted,
  startedAtMillis = startedAtMillis,
  completedAtMillis = completedAtMillis,
)
