package red.line.studentsuite.feature.study

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import red.line.studentsuite.core.database.StudentSuiteDatabase
import red.line.studentsuite.core.database.entity.CourseEntity
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager
import red.line.studentsuite.feature.study.data.RoomStudyRepository
import red.line.studentsuite.feature.study.domain.FlashcardDeckItem
import red.line.studentsuite.feature.study.domain.FlashcardItem
import red.line.studentsuite.feature.study.domain.QuestionDifficulty
import red.line.studentsuite.feature.study.domain.QuestionItem
import red.line.studentsuite.feature.study.domain.QuestionType
import red.line.studentsuite.feature.study.domain.QuizConfig
import red.line.studentsuite.feature.study.domain.QuizEngine
import red.line.studentsuite.feature.study.domain.ReviewRating
import red.line.studentsuite.feature.study.domain.SpacedRepetitionConfig
import red.line.studentsuite.feature.study.domain.SpacedRepetitionEngine
import red.line.studentsuite.feature.study.domain.StudyAnalyticsEngine
import red.line.studentsuite.feature.study.domain.StudySessionItem

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudyFeatureTest {

  private lateinit var db: StudentSuiteDatabase
  private lateinit var repository: RoomStudyRepository

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(context, StudentSuiteDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    repository = RoomStudyRepository(
      studyDao = db.studyDao(),
      plannerDao = db.plannerDao(),
      workspaceManager = LocalWorkspaceManager(context),
    )
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun `spaced repetition engine computes deterministic intervals across ratings and manual mode`() {
    val baseCard = FlashcardItem(id = 1L, deckId = 1L, frontText = "Eigenvalue", backText = "مقدار ویژه")
    val config = SpacedRepetitionConfig(
      againDelayMinutes = 10,
      hardIntervalDays = 1,
      mediumIntervalDays = 3,
      easyIntervalDays = 6,
    )
    val now = 1_700_000_000_000L

    val againCard = SpacedRepetitionEngine.computeNextReview(baseCard, ReviewRating.AGAIN, config, now)
    assertEquals(0, againCard.intervalDays)
    assertEquals(0, againCard.repetitions)
    assertEquals(now + 10 * 60_000L, againCard.nextReviewAtMillis)

    val mediumCard = SpacedRepetitionEngine.computeNextReview(baseCard, ReviewRating.MEDIUM, config, now)
    assertEquals(3, mediumCard.intervalDays)
    assertEquals(1, mediumCard.repetitions)

    val easySecond = SpacedRepetitionEngine.computeNextReview(mediumCard, ReviewRating.EASY, config, now)
    assertTrue(easySecond.intervalDays > mediumCard.intervalDays)

    val manual = SpacedRepetitionEngine.recordManualReview(mediumCard, now + 5_000L)
    assertEquals(mediumCard.intervalDays, manual.intervalDays)
    assertEquals(mediumCard.nextReviewAtMillis, manual.nextReviewAtMillis)
    assertEquals(mediumCard.totalReviews + 1, manual.totalReviews)
  }

  @Test
  fun `quiz engine supports all 5 question types grading and essay self evaluation`() {
    val q1 = QuestionItem(
      id = 1,
      questionType = QuestionType.MULTIPLE_CHOICE,
      prompt = "2 + 2 = ?",
      options = listOf("3", "4", "5", "6"),
      correctAnswer = "4",
      points = 2.0,
    )
    val q2 = QuestionItem(
      id = 2,
      questionType = QuestionType.TRUE_FALSE,
      prompt = "پی عدد گنگ است",
      options = listOf("صحیح", "غلط"),
      correctAnswer = "صحیح",
      points = 1.0,
    )
    val q3 = QuestionItem(
      id = 3,
      questionType = QuestionType.SHORT_ANSWER,
      prompt = "پایتخت ایران",
      correctAnswer = "تهران",
      points = 1.0,
    )
    val q4 = QuestionItem(
      id = 4,
      questionType = QuestionType.FILL_IN_BLANK,
      prompt = "تعداد بایت‌های یک کیلوبایت در مبنای دو ___ است",
      correctAnswer = "1024",
      points = 1.0,
    )
    val q5 = QuestionItem(
      id = 5,
      questionType = QuestionType.ESSAY,
      prompt = "مفهوم چندریختی را توضیح دهید",
      correctAnswer = "امکان رفتار متفاوت زیرکلاس‌ها از طریق رابط مشترک",
      points = 3.0,
    )

    val selected = QuizEngine.selectQuestions(
      bank = listOf(q1, q2, q3, q4, q5),
      config = QuizConfig(questionCount = 5, randomize = false),
    )
    assertEquals(5, selected.size)

    val attempt = QuizEngine.gradeQuiz(
      title = "آزمون جامع",
      courseId = null,
      questions = selected,
      answersByQuestionId = mapOf(
        1L to "4",
        2L to "صحیح",
        3L to "  تهران ",
        4L to "۱۰۲۴", // Persian digits normalized cleanly!
        5L to "پاسخ تشریحی دانشجو درباره وراثت و چندریختی",
      ),
      durationSeconds = 95,
    )

    // First 4 auto-graded correct (5 pts); essay pending self review
    assertEquals(4, attempt.correctCount)
    assertEquals(5.0, attempt.earnedPoints, 0.01)
    assertEquals(8.0, attempt.maxPoints, 0.01)
    assertTrue(attempt.answers.last().needsSelfReview)

    val updated = QuizEngine.applySelfReviewGrade(attempt, questionId = 5L, markCorrect = true)
    assertEquals(5, updated.correctCount)
    assertEquals(8.0, updated.earnedPoints, 0.01)
    assertEquals(100.0, updated.scorePercentage, 0.01)
    assertFalse(updated.answers.last().needsSelfReview)
  }

  @Test
  fun `room study repository persists decks cards quiz attempts sessions and analytics`() = runTest {
    val courseId = db.plannerDao().upsertCourse(
      CourseEntity(
        code = "CS201",
        name = "Operating Systems",
        instructor = "Dr. Karimi",
        credits = 3,
        semester = "1404-2",
      ),
    )

    val deckId = repository.saveDeck(
      FlashcardDeckItem(
        courseId = courseId,
        title = "OS Scheduling",
        schedulerEnabled = true,
      ),
    )
    val cardId = repository.saveFlashcard(
      FlashcardItem(
        deckId = deckId,
        frontText = "SJF",
        backText = "Shortest Job First",
        formulaText = "Avg Wait Min",
        isDifficult = true,
      ),
    )
    val snapshotAfterCard = repository.observeStudySnapshot().first()
    assertEquals(1, snapshotAfterCard.decks.size)
    assertEquals(1, snapshotAfterCard.decks.first().cardCount)

    val savedCard = snapshotAfterCard.flashcards.first { it.id == cardId }
    val reviewed = repository.reviewFlashcard(savedCard, ReviewRating.EASY, useSpacedRepetition = true)
    assertTrue(reviewed.intervalDays >= 6)
    assertEquals(1, repository.observeStudySnapshot().first().reviewLogs.size)

    repository.saveQuestion(
      QuestionItem(
        courseId = courseId,
        topic = "Processes",
        questionType = QuestionType.MULTIPLE_CHOICE,
        prompt = "Which state waits for I/O?",
        options = listOf("Ready", "Waiting", "Terminated", "New"),
        correctAnswer = "Waiting",
        difficulty = QuestionDifficulty.EASY,
      ),
    )

    val now = System.currentTimeMillis()
    repository.saveStudySession(
      StudySessionItem(
        courseId = courseId,
        topic = "Deadlocks",
        plannedMinutes = 50,
        actualMinutes = 45,
        notes = "Banker's Algorithm solved",
        isCompleted = true,
        startedAtMillis = now - 45 * 60_000L,
        completedAtMillis = now,
      ),
    )

    val finalSnap = repository.observeStudySnapshot().first()
    assertEquals(1, finalSnap.questions.size)
    assertEquals(1, finalSnap.studySessions.size)

    val analytics = StudyAnalyticsEngine.buildSummary(finalSnap, dailyGoalMinutes = 90, nowMillis = now)
    assertEquals(45, analytics.todayMinutes)
    assertEquals(0.5f, analytics.dailyGoalProgress, 0.02f)
    assertEquals(7, analytics.weeklySeries.size)
    assertEquals(1, analytics.courseBreakdown.size)
    assertEquals("Operating Systems", analytics.courseBreakdown.first().courseName.fa)
  }
}
