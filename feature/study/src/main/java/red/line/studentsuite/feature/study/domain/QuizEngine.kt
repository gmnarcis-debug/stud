package red.line.studentsuite.feature.study.domain

import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object QuizEngine {
  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  fun selectQuestions(
    bank: List<QuestionItem>,
    config: QuizConfig,
    random: Random = Random.Default,
  ): List<QuestionItem> {
    val normalizedTopic = config.topicFilter.trim()
    val filtered = bank.filter { q ->
      val courseOk = config.courseId == null || q.courseId == config.courseId
      val topicOk = normalizedTopic.isBlank() ||
        q.topic.contains(normalizedTopic, ignoreCase = true) ||
        q.prompt.contains(normalizedTopic, ignoreCase = true)
      val difficultyOk = config.difficultyFilter == null || q.difficulty == config.difficultyFilter
      courseOk && topicOk && difficultyOk
    }
    val ordered = if (config.randomize) filtered.shuffled(random) else filtered
    return ordered.take(config.questionCount.coerceAtLeast(1))
  }

  fun gradeQuiz(
    title: String,
    courseId: Long?,
    questions: List<QuestionItem>,
    answersByQuestionId: Map<Long, String>,
    durationSeconds: Int,
    completedAtMillis: Long = System.currentTimeMillis(),
  ): QuizAttemptItem {
    val records = questions.map { question ->
      val userAns = answersByQuestionId[question.id].orEmpty().trim()
      when (question.questionType) {
        QuestionType.MULTIPLE_CHOICE,
        QuestionType.TRUE_FALSE,
        QuestionType.SHORT_ANSWER,
        QuestionType.FILL_IN_BLANK,
        -> {
          val isMatch = normalizeForCompare(userAns) == normalizeForCompare(question.correctAnswer)
          QuizAnswerRecord(
            questionId = question.id,
            questionType = question.questionType.name,
            prompt = question.prompt,
            options = question.options,
            userAnswer = userAns,
            correctAnswer = question.correctAnswer,
            explanation = question.explanation,
            maxPoints = question.points,
            earnedPoints = if (isMatch) question.points else 0.0,
            isCorrect = isMatch,
            needsSelfReview = false,
          )
        }
        QuestionType.ESSAY -> {
          // Offline non-AI grading: essay responses are flagged for explicit user self-evaluation against model answer.
          val hasContent = userAns.isNotBlank()
          val initialMatch = hasContent && normalizeForCompare(userAns) == normalizeForCompare(question.correctAnswer)
          QuizAnswerRecord(
            questionId = question.id,
            questionType = question.questionType.name,
            prompt = question.prompt,
            options = question.options,
            userAnswer = userAns,
            correctAnswer = question.correctAnswer,
            explanation = question.explanation,
            maxPoints = question.points,
            earnedPoints = if (initialMatch) question.points else 0.0,
            isCorrect = initialMatch,
            needsSelfReview = hasContent && !initialMatch,
          )
        }
      }
    }

    return buildAttemptFromRecords(
      id = 0L,
      courseId = courseId,
      title = title,
      records = records,
      durationSeconds = durationSeconds,
      completedAtMillis = completedAtMillis,
    )
  }

  fun applySelfReviewGrade(
    attempt: QuizAttemptItem,
    questionId: Long,
    markCorrect: Boolean,
  ): QuizAttemptItem {
    val updatedRecords = attempt.answers.map { rec ->
      if (rec.questionId != questionId) {
        rec
      } else {
        rec.copy(
          isCorrect = markCorrect,
          earnedPoints = if (markCorrect) rec.maxPoints else 0.0,
          needsSelfReview = false,
        )
      }
    }
    return buildAttemptFromRecords(
      id = attempt.id,
      courseId = attempt.courseId,
      title = attempt.title,
      records = updatedRecords,
      durationSeconds = attempt.durationSeconds,
      completedAtMillis = attempt.completedAtMillis,
    )
  }

  private fun buildAttemptFromRecords(
    id: Long,
    courseId: Long?,
    title: String,
    records: List<QuizAnswerRecord>,
    durationSeconds: Int,
    completedAtMillis: Long,
  ): QuizAttemptItem {
    val maxPts = records.sumOf { it.maxPoints }
    val earnedPts = records.sumOf { it.earnedPoints }
    val correctCnt = records.count { it.isCorrect }
    val pct = if (maxPts > 0.0) ((earnedPts / maxPts) * 1000.0).roundToInt() / 10.0 else 0.0
    return QuizAttemptItem(
      id = id,
      courseId = courseId,
      title = title.ifBlank { "آزمون تمرینی" },
      totalQuestions = records.size,
      correctCount = correctCnt,
      earnedPoints = earnedPts,
      maxPoints = maxPts,
      scorePercentage = pct.coerceIn(0.0, 100.0),
      durationSeconds = durationSeconds.coerceAtLeast(0),
      answers = records,
      completedAtMillis = completedAtMillis,
    )
  }

  fun encodeOptions(options: List<String>): String = runCatching {
    json.encodeToString(options)
  }.getOrDefault("[]")

  fun decodeOptions(raw: String): List<String> = runCatching {
    if (raw.isBlank()) emptyList() else json.decodeFromString<List<String>>(raw)
  }.getOrDefault(emptyList())

  fun encodeAnswerRecords(records: List<QuizAnswerRecord>): String = runCatching {
    json.encodeToString(records)
  }.getOrDefault("[]")

  fun decodeAnswerRecords(raw: String): List<QuizAnswerRecord> = runCatching {
    if (raw.isBlank()) emptyList() else json.decodeFromString<List<QuizAnswerRecord>>(raw)
  }.getOrDefault(emptyList())

  fun normalizeForCompare(input: String): String {
    val trimmed = input.trim().lowercase()
    val sb = StringBuilder(trimmed.length)
    var prevSpace = false
    for (ch in trimmed) {
      val mapped = when (ch) {
        '۰', '٠' -> '0'
        '۱', '١' -> '1'
        '۲', '٢' -> '2'
        '۳', '٣' -> '3'
        '۴', '٤' -> '4'
        '۵', '٥' -> '5'
        '۶', '٦' -> '6'
        '۷', '٧' -> '7'
        '۸', '٨' -> '8'
        '۹', '٩' -> '9'
        'ي' -> 'ی'
        'ك' -> 'ک'
        else -> ch
      }
      if (mapped.isWhitespace()) {
        if (!prevSpace) {
          sb.append(' ')
          prevSpace = true
        }
      } else {
        sb.append(mapped)
        prevSpace = false
      }
    }
    return sb.toString().trim()
  }
}
