package red.line.studentsuite.feature.study.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.model.UserPreferences
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.storage.preferences.UserPreferencesRepository
import red.line.studentsuite.feature.study.domain.CardFilterMode
import red.line.studentsuite.feature.study.domain.FlashcardDeckItem
import red.line.studentsuite.feature.study.domain.FlashcardItem
import red.line.studentsuite.feature.study.domain.QuestionItem
import red.line.studentsuite.feature.study.domain.QuizAttemptItem
import red.line.studentsuite.feature.study.domain.QuizConfig
import red.line.studentsuite.feature.study.domain.QuizEngine
import red.line.studentsuite.feature.study.domain.ReviewRating
import red.line.studentsuite.feature.study.domain.SpacedRepetitionConfig
import red.line.studentsuite.feature.study.domain.StudyAnalyticsEngine
import red.line.studentsuite.feature.study.domain.StudyAnalyticsSummary
import red.line.studentsuite.feature.study.domain.StudyReminderScheduler
import red.line.studentsuite.feature.study.domain.StudyRepository
import red.line.studentsuite.feature.study.domain.StudySessionItem
import red.line.studentsuite.feature.study.domain.StudySnapshot

enum class StudyTab(val label: LocalizedText) {
  FLASHCARDS(LocalizedText("فلش‌کارت و مرور", "Flashcards")),
  QUIZZES(LocalizedText("بانک سؤال و آزمون", "Quizzes & Bank")),
  PLANNER_STATS(LocalizedText("مطالعه و آمار", "Timer & Stats")),
}

enum class QuizMode {
  BANK_AND_SETUP,
  TAKING_QUIZ,
  VIEWING_RESULT,
}

enum class TimerPhase(val label: LocalizedText) {
  FOCUS(LocalizedText("تمرکز مطالعه", "Focus Study")),
  BREAK(LocalizedText("استراحت کوتاه", "Short Break")),
}

data class StudyUiState(
  val selectedTab: StudyTab = StudyTab.FLASHCARDS,
  val snapshot: StudySnapshot = StudySnapshot(),
  val analytics: StudyAnalyticsSummary = StudyAnalyticsSummary(),
  val spacedRepetitionConfig: SpacedRepetitionConfig = SpacedRepetitionConfig(),
  // Flashcards state
  val selectedDeck: FlashcardDeckItem? = null,
  val cardFilterMode: CardFilterMode = CardFilterMode.ALL,
  val deckCards: List<FlashcardItem> = emptyList(),
  val isReviewingDeck: Boolean = false,
  val reviewQueue: List<FlashcardItem> = emptyList(),
  val reviewIndex: Int = 0,
  val isCardFlipped: Boolean = false,
  val reviewedInSessionCount: Int = 0,
  // Quiz state
  val quizMode: QuizMode = QuizMode.BANK_AND_SETUP,
  val activeQuizTitle: String = "",
  val activeQuizCourseId: Long? = null,
  val activeQuizQuestions: List<QuestionItem> = emptyList(),
  val activeQuizIndex: Int = 0,
  val activeQuizAnswers: Map<Long, String> = emptyMap(),
  val activeQuizTotalSeconds: Int = 600,
  val activeQuizRemainingSeconds: Int = 600,
  val viewedAttempt: QuizAttemptItem? = null,
  // Timer state
  val timerPhase: TimerPhase = TimerPhase.FOCUS,
  val focusDurationMinutes: Int = 25,
  val breakDurationMinutes: Int = 5,
  val timerRemainingSeconds: Int = 25 * 60,
  val isTimerRunning: Boolean = false,
  val elapsedFocusSeconds: Int = 0,
  val activeSessionCourseId: Long? = null,
  val activeSessionTopic: String = "",
  val activeSessionGoal: String = "",
  val activeSessionNotes: String = "",
  val noticeMessage: LocalizedText? = null,
)

private data class StudyControlState(
  val selectedTab: StudyTab = StudyTab.FLASHCARDS,
  val selectedDeckId: Long? = null,
  val cardFilterMode: CardFilterMode = CardFilterMode.ALL,
  val isReviewingDeck: Boolean = false,
  val reviewIndex: Int = 0,
  val isCardFlipped: Boolean = false,
  val reviewedCardIdsInSession: Set<Long> = emptySet(),
  val spacedRepetitionConfig: SpacedRepetitionConfig = SpacedRepetitionConfig(),
  // Quiz
  val quizMode: QuizMode = QuizMode.BANK_AND_SETUP,
  val activeQuizTitle: String = "",
  val activeQuizCourseId: Long? = null,
  val activeQuizQuestions: List<QuestionItem> = emptyList(),
  val activeQuizIndex: Int = 0,
  val activeQuizAnswers: Map<Long, String> = emptyMap(),
  val activeQuizTotalSeconds: Int = 600,
  val activeQuizRemainingSeconds: Int = 600,
  val viewedAttemptId: Long? = null,
  val lastCompletedAttempt: QuizAttemptItem? = null,
  // Timer
  val timerPhase: TimerPhase = TimerPhase.FOCUS,
  val focusDurationMinutes: Int = 25,
  val breakDurationMinutes: Int = 5,
  val timerRemainingSeconds: Int = 25 * 60,
  val isTimerRunning: Boolean = false,
  val elapsedFocusSeconds: Int = 0,
  val activeSessionCourseId: Long? = null,
  val activeSessionTopic: String = "",
  val activeSessionGoal: String = "",
  val activeSessionNotes: String = "",
  val noticeMessage: LocalizedText? = null,
)

class StudyViewModel(
  private val repository: StudyRepository,
  private val preferencesRepository: UserPreferencesRepository? = null,
  private val reminderScheduler: StudyReminderScheduler? = null,
) : ViewModel() {

  private val controlState = MutableStateFlow(StudyControlState())
  private var studyTimerJob: Job? = null
  private var quizTimerJob: Job? = null

  private val prefsFlow = preferencesRepository?.preferencesFlow
    ?: MutableStateFlow(UserPreferences())

  val uiState: StateFlow<StudyUiState> = combine(
    repository.observeStudySnapshot(),
    prefsFlow,
    controlState,
  ) { snapshot, prefs, control ->
    val now = System.currentTimeMillis()
    val selectedDeck = control.selectedDeckId?.let { id -> snapshot.decks.firstOrNull { it.id == id } }
    val allDeckCards = if (selectedDeck != null) {
      snapshot.flashcards.filter { it.deckId == selectedDeck.id }
    } else {
      emptyList()
    }
    val filteredCards = when (control.cardFilterMode) {
      CardFilterMode.ALL -> allDeckCards
      CardFilterMode.DUE -> allDeckCards.filter { it.isDue(now) }
      CardFilterMode.DIFFICULT -> allDeckCards.filter { it.isDifficult }
      CardFilterMode.IMPORTANT -> allDeckCards.filter { it.isImportant }
    }
    val reviewQueue = if (control.isReviewingDeck) {
      filteredCards.ifEmpty { allDeckCards }
    } else {
      emptyList()
    }
    val viewedAttempt = control.viewedAttemptId?.let { id ->
      snapshot.quizAttempts.firstOrNull { it.id == id }
    } ?: control.lastCompletedAttempt

    val analytics = StudyAnalyticsEngine.buildSummary(
      snapshot = snapshot,
      dailyGoalMinutes = prefs.dailyStudyGoalMinutes,
      nowMillis = now,
    )

    StudyUiState(
      selectedTab = control.selectedTab,
      snapshot = snapshot,
      analytics = analytics,
      spacedRepetitionConfig = control.spacedRepetitionConfig,
      selectedDeck = selectedDeck,
      cardFilterMode = control.cardFilterMode,
      deckCards = filteredCards,
      isReviewingDeck = control.isReviewingDeck,
      reviewQueue = reviewQueue,
      reviewIndex = control.reviewIndex.coerceIn(0, (reviewQueue.size - 1).coerceAtLeast(0)),
      isCardFlipped = control.isCardFlipped,
      reviewedInSessionCount = control.reviewedCardIdsInSession.size,
      quizMode = control.quizMode,
      activeQuizTitle = control.activeQuizTitle,
      activeQuizCourseId = control.activeQuizCourseId,
      activeQuizQuestions = control.activeQuizQuestions,
      activeQuizIndex = control.activeQuizIndex,
      activeQuizAnswers = control.activeQuizAnswers,
      activeQuizTotalSeconds = control.activeQuizTotalSeconds,
      activeQuizRemainingSeconds = control.activeQuizRemainingSeconds,
      viewedAttempt = viewedAttempt,
      timerPhase = control.timerPhase,
      focusDurationMinutes = control.focusDurationMinutes,
      breakDurationMinutes = control.breakDurationMinutes,
      timerRemainingSeconds = control.timerRemainingSeconds,
      isTimerRunning = control.isTimerRunning,
      elapsedFocusSeconds = control.elapsedFocusSeconds,
      activeSessionCourseId = control.activeSessionCourseId,
      activeSessionTopic = control.activeSessionTopic,
      activeSessionGoal = control.activeSessionGoal,
      activeSessionNotes = control.activeSessionNotes,
      noticeMessage = control.noticeMessage,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = StudyUiState(),
  )

  fun selectTab(tab: StudyTab) {
    controlState.update { it.copy(selectedTab = tab) }
  }

  // ---- Flashcards ----

  fun selectDeck(deckId: Long?) {
    controlState.update {
      it.copy(
        selectedDeckId = deckId,
        isReviewingDeck = false,
        reviewIndex = 0,
        isCardFlipped = false,
        reviewedCardIdsInSession = emptySet(),
      )
    }
  }

  fun setCardFilter(mode: CardFilterMode) {
    controlState.update {
      it.copy(
        cardFilterMode = mode,
        reviewIndex = 0,
        isCardFlipped = false,
      )
    }
  }

  fun saveDeck(deck: FlashcardDeckItem) {
    viewModelScope.launch {
      val id = repository.saveDeck(deck)
      if (deck.id == 0L) {
        controlState.update { it.copy(selectedDeckId = id) }
      }
    }
  }

  fun setDeckSchedulerEnabled(deckId: Long, enabled: Boolean) {
    viewModelScope.launch {
      repository.setDeckSchedulerEnabled(deckId, enabled)
    }
  }

  fun deleteDeck(deckId: Long) {
    viewModelScope.launch {
      if (controlState.value.selectedDeckId == deckId) {
        selectDeck(null)
      }
      repository.deleteDeck(deckId)
    }
  }

  fun updateSpacedRepetitionConfig(config: SpacedRepetitionConfig) {
    controlState.update { it.copy(spacedRepetitionConfig = config) }
  }

  fun saveFlashcard(card: FlashcardItem) {
    viewModelScope.launch {
      repository.saveFlashcard(card)
    }
  }

  fun toggleCardFlags(cardId: Long, isDifficult: Boolean, isImportant: Boolean) {
    viewModelScope.launch {
      repository.toggleCardFlags(cardId, isDifficult, isImportant)
    }
  }

  fun deleteFlashcard(card: FlashcardItem) {
    viewModelScope.launch {
      repository.deleteFlashcard(card)
    }
  }

  suspend fun importCardImageFromUri(uri: Uri): String? {
    return when (val res = repository.importCardImageFromUri(uri)) {
      is AppResult.Success -> res.data
      is AppResult.Error -> {
        controlState.update { it.copy(noticeMessage = res.error.message) }
        null
      }
      AppResult.Loading -> null
    }
  }

  fun startDeckReview() {
    val queue = uiState.value.deckCards
    if (queue.isEmpty()) {
      controlState.update {
        it.copy(
          noticeMessage = LocalizedText("کارتی برای مرور در این فیلتر وجود ندارد", "No cards match this filter"),
        )
      }
      return
    }
    controlState.update {
      it.copy(
        isReviewingDeck = true,
        reviewIndex = 0,
        isCardFlipped = false,
        reviewedCardIdsInSession = emptySet(),
      )
    }
  }

  fun stopDeckReview() {
    controlState.update {
      it.copy(isReviewingDeck = false, isCardFlipped = false)
    }
  }

  fun flipCard() {
    controlState.update { it.copy(isCardFlipped = !it.isCardFlipped) }
  }

  fun navigateReviewCard(delta: Int) {
    val queue = uiState.value.reviewQueue
    if (queue.isEmpty()) return
    controlState.update {
      val nextIdx = (it.reviewIndex + delta).coerceIn(0, queue.lastIndex)
      it.copy(reviewIndex = nextIdx, isCardFlipped = false)
    }
  }

  fun rateCurrentCard(rating: ReviewRating) {
    val state = uiState.value
    val deck = state.selectedDeck ?: return
    val queue = state.reviewQueue
    val card = queue.getOrNull(state.reviewIndex) ?: return

    viewModelScope.launch {
      repository.reviewFlashcard(
        card = card,
        rating = rating,
        useSpacedRepetition = deck.schedulerEnabled,
        config = state.spacedRepetitionConfig,
      )
      controlState.update { ctrl ->
        val nextReviewed = ctrl.reviewedCardIdsInSession + card.id
        val nextIdx = if (ctrl.reviewIndex + 1 < queue.size) ctrl.reviewIndex + 1 else 0
        ctrl.copy(
          reviewedCardIdsInSession = nextReviewed,
          reviewIndex = nextIdx,
          isCardFlipped = false,
        )
      }
    }
  }

  // ---- Question Bank & Quizzes ----

  fun saveQuestion(question: QuestionItem) {
    viewModelScope.launch {
      repository.saveQuestion(question)
    }
  }

  fun deleteQuestion(questionId: Long) {
    viewModelScope.launch {
      repository.deleteQuestion(questionId)
    }
  }

  fun startQuiz(config: QuizConfig) {
    val selected = QuizEngine.selectQuestions(
      bank = uiState.value.snapshot.questions,
      config = config,
    )
    if (selected.isEmpty()) {
      controlState.update {
        it.copy(
          noticeMessage = LocalizedText(
            "هیچ سؤالی با فیلتر انتخابی یافت نشد",
            "No questions match the selected quiz criteria",
          ),
        )
      }
      return
    }
    val totalSecs = (config.timeLimitMinutes.coerceIn(1, 180)) * 60
    quizTimerJob?.cancel()
    controlState.update {
      it.copy(
        quizMode = QuizMode.TAKING_QUIZ,
        activeQuizTitle = config.title.ifBlank {
          LocalizedText("آزمون تمرینی", "Practice Quiz").fa
        },
        activeQuizCourseId = config.courseId,
        activeQuizQuestions = selected,
        activeQuizIndex = 0,
        activeQuizAnswers = emptyMap(),
        activeQuizTotalSeconds = totalSecs,
        activeQuizRemainingSeconds = totalSecs,
        viewedAttemptId = null,
        lastCompletedAttempt = null,
      )
    }
    quizTimerJob = viewModelScope.launch {
      while (controlState.value.quizMode == QuizMode.TAKING_QUIZ &&
        controlState.value.activeQuizRemainingSeconds > 0
      ) {
        delay(1_000L)
        val remaining = controlState.value.activeQuizRemainingSeconds - 1
        controlState.update { it.copy(activeQuizRemainingSeconds = remaining.coerceAtLeast(0)) }
        if (remaining <= 0) {
          submitActiveQuiz()
          break
        }
      }
    }
  }

  fun selectQuizAnswer(questionId: Long, answer: String) {
    controlState.update {
      it.copy(activeQuizAnswers = it.activeQuizAnswers + (questionId to answer))
    }
  }

  fun navigateQuizQuestion(index: Int) {
    val maxIdx = (controlState.value.activeQuizQuestions.size - 1).coerceAtLeast(0)
    controlState.update {
      it.copy(activeQuizIndex = index.coerceIn(0, maxIdx))
    }
  }

  fun submitActiveQuiz() {
    quizTimerJob?.cancel()
    val ctrl = controlState.value
    if (ctrl.activeQuizQuestions.isEmpty()) return
    val spentSeconds = (ctrl.activeQuizTotalSeconds - ctrl.activeQuizRemainingSeconds).coerceAtLeast(1)
    val graded = QuizEngine.gradeQuiz(
      title = ctrl.activeQuizTitle,
      courseId = ctrl.activeQuizCourseId,
      questions = ctrl.activeQuizQuestions,
      answersByQuestionId = ctrl.activeQuizAnswers,
      durationSeconds = spentSeconds,
    )
    viewModelScope.launch {
      val id = repository.saveQuizAttempt(graded)
      controlState.update {
        it.copy(
          quizMode = QuizMode.VIEWING_RESULT,
          viewedAttemptId = id,
          lastCompletedAttempt = graded.copy(id = id),
        )
      }
    }
  }

  fun viewQuizAttempt(attempt: QuizAttemptItem) {
    quizTimerJob?.cancel()
    controlState.update {
      it.copy(
        quizMode = QuizMode.VIEWING_RESULT,
        viewedAttemptId = attempt.id,
        lastCompletedAttempt = attempt,
      )
    }
  }

  fun closeQuizResultOrRunner() {
    quizTimerJob?.cancel()
    controlState.update {
      it.copy(
        quizMode = QuizMode.BANK_AND_SETUP,
        activeQuizQuestions = emptyList(),
        activeQuizAnswers = emptyMap(),
        viewedAttemptId = null,
        lastCompletedAttempt = null,
      )
    }
  }

  fun selfGradeEssayQuestion(questionId: Long, markCorrect: Boolean) {
    val attempt = uiState.value.viewedAttempt ?: return
    val updated = QuizEngine.applySelfReviewGrade(attempt, questionId, markCorrect)
    viewModelScope.launch {
      val id = repository.saveQuizAttempt(updated)
      controlState.update {
        it.copy(
          viewedAttemptId = id,
          lastCompletedAttempt = updated.copy(id = id),
        )
      }
    }
  }

  fun deleteQuizAttempt(attemptId: Long) {
    viewModelScope.launch {
      repository.deleteQuizAttempt(attemptId)
      if (controlState.value.viewedAttemptId == attemptId) {
        closeQuizResultOrRunner()
      }
    }
  }

  // ---- Study Timer, Goals, Sessions & Reminders ----

  fun updateTimerConfig(
    focusMinutes: Int? = null,
    breakMinutes: Int? = null,
    courseId: Long? = controlState.value.activeSessionCourseId,
    topic: String? = null,
    goal: String? = null,
    notes: String? = null,
  ) {
    controlState.update { ctrl ->
      val nextFocus = (focusMinutes ?: ctrl.focusDurationMinutes).coerceIn(5, 180)
      val nextBreak = (breakMinutes ?: ctrl.breakDurationMinutes).coerceIn(1, 60)
      val nextRemaining = if (!ctrl.isTimerRunning) {
        if (ctrl.timerPhase == TimerPhase.FOCUS) nextFocus * 60 else nextBreak * 60
      } else {
        ctrl.timerRemainingSeconds
      }
      ctrl.copy(
        focusDurationMinutes = nextFocus,
        breakDurationMinutes = nextBreak,
        timerRemainingSeconds = nextRemaining,
        activeSessionCourseId = courseId,
        activeSessionTopic = topic ?: ctrl.activeSessionTopic,
        activeSessionGoal = goal ?: ctrl.activeSessionGoal,
        activeSessionNotes = notes ?: ctrl.activeSessionNotes,
      )
    }
  }

  fun switchTimerPhase(phase: TimerPhase) {
    studyTimerJob?.cancel()
    controlState.update { ctrl ->
      val mins = if (phase == TimerPhase.FOCUS) ctrl.focusDurationMinutes else ctrl.breakDurationMinutes
      ctrl.copy(
        timerPhase = phase,
        isTimerRunning = false,
        timerRemainingSeconds = mins * 60,
      )
    }
  }

  fun toggleStudyTimer() {
    if (controlState.value.isTimerRunning) {
      pauseStudyTimer()
    } else {
      startStudyTimer()
    }
  }

  private fun startStudyTimer() {
    studyTimerJob?.cancel()
    controlState.update { it.copy(isTimerRunning = true) }
    studyTimerJob = viewModelScope.launch {
      while (controlState.value.isTimerRunning && controlState.value.timerRemainingSeconds > 0) {
        delay(1_000L)
        controlState.update { ctrl ->
          val nextRem = (ctrl.timerRemainingSeconds - 1).coerceAtLeast(0)
          val nextElapsedFocus = if (ctrl.timerPhase == TimerPhase.FOCUS) {
            ctrl.elapsedFocusSeconds + 1
          } else {
            ctrl.elapsedFocusSeconds
          }
          ctrl.copy(
            timerRemainingSeconds = nextRem,
            elapsedFocusSeconds = nextElapsedFocus,
          )
        }
        if (controlState.value.timerRemainingSeconds <= 0) {
          controlState.update { it.copy(isTimerRunning = false) }
          if (controlState.value.timerPhase == TimerPhase.FOCUS) {
            completeAndLogCurrentTimerSession()
          } else {
            controlState.update {
              it.copy(
                timerPhase = TimerPhase.FOCUS,
                timerRemainingSeconds = it.focusDurationMinutes * 60,
                noticeMessage = LocalizedText("زمان استراحت تمام شد؛ آماده مطالعه!", "Break finished — ready to study!"),
              )
            }
          }
          break
        }
      }
    }
  }

  private fun pauseStudyTimer() {
    studyTimerJob?.cancel()
    controlState.update { it.copy(isTimerRunning = false) }
  }

  fun resetStudyTimer() {
    studyTimerJob?.cancel()
    controlState.update { ctrl ->
      val mins = if (ctrl.timerPhase == TimerPhase.FOCUS) ctrl.focusDurationMinutes else ctrl.breakDurationMinutes
      ctrl.copy(
        isTimerRunning = false,
        timerRemainingSeconds = mins * 60,
        elapsedFocusSeconds = 0,
      )
    }
  }

  fun completeAndLogCurrentTimerSession() {
    studyTimerJob?.cancel()
    val ctrl = controlState.value
    val loggedMinutes = ((ctrl.elapsedFocusSeconds + 30) / 60).coerceAtLeast(1)
    val now = System.currentTimeMillis()
    val session = StudySessionItem(
      courseId = ctrl.activeSessionCourseId,
      topic = ctrl.activeSessionTopic.ifBlank {
        LocalizedText("جلسه تمرکز", "Focus Session").fa
      },
      goal = ctrl.activeSessionGoal,
      plannedMinutes = ctrl.focusDurationMinutes,
      actualMinutes = loggedMinutes,
      notes = ctrl.activeSessionNotes,
      isCompleted = true,
      startedAtMillis = now - loggedMinutes * 60_000L,
      completedAtMillis = now,
    )
    viewModelScope.launch {
      repository.saveStudySession(session)
      controlState.update {
        it.copy(
          isTimerRunning = false,
          elapsedFocusSeconds = 0,
          timerRemainingSeconds = it.focusDurationMinutes * 60,
          noticeMessage = LocalizedText(
            "جلسه مطالعه ($loggedMinutes دقیقه) ثبت شد",
            "Study session ($loggedMinutes min) logged",
          ),
        )
      }
    }
  }

  fun saveStudySession(session: StudySessionItem) {
    viewModelScope.launch {
      repository.saveStudySession(session)
    }
  }

  fun deleteStudySession(sessionId: Long) {
    viewModelScope.launch {
      repository.deleteStudySession(sessionId)
    }
  }

  fun updateDailyStudyGoal(minutes: Int) {
    val safe = minutes.coerceIn(15, 720)
    viewModelScope.launch {
      preferencesRepository?.setDailyStudyGoalMinutes(safe)
    }
  }

  fun scheduleSessionReminder(
    title: String,
    notes: String,
    triggerAtMillis: Long,
    sessionId: Long? = null,
  ) {
    val scheduler = reminderScheduler ?: return
    viewModelScope.launch {
      scheduler.scheduleStudySessionReminder(
        title = title,
        notes = notes,
        triggerAtMillis = triggerAtMillis,
        sessionId = sessionId,
      )
      controlState.update {
        it.copy(
          noticeMessage = LocalizedText(
            "یادآور جلسه مطالعه در زمان‌بندی دستگاه ثبت شد",
            "Study session reminder scheduled",
          ),
        )
      }
    }
  }

  fun dismissNotice() {
    controlState.update { it.copy(noticeMessage = null) }
  }

  override fun onCleared() {
    studyTimerJob?.cancel()
    quizTimerJob?.cancel()
    super.onCleared()
  }

  class Factory(
    private val repository: StudyRepository,
    private val preferencesRepository: UserPreferencesRepository? = null,
    private val reminderScheduler: StudyReminderScheduler? = null,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      StudyViewModel(
        repository = repository,
        preferencesRepository = preferencesRepository,
        reminderScheduler = reminderScheduler,
      ) as T
  }
}
