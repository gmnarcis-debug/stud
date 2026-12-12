package red.line.studentsuite.feature.study.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.EmptyStatePanel
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.feature.study.domain.QuestionDifficulty
import red.line.studentsuite.feature.study.domain.QuestionItem
import red.line.studentsuite.feature.study.domain.QuestionType
import red.line.studentsuite.feature.study.domain.QuizAttemptItem
import red.line.studentsuite.feature.study.domain.QuizConfig
import red.line.studentsuite.feature.study.domain.StudyCourseRef

@Composable
fun QuizzesSection(
  uiState: StudyUiState,
  onSaveQuestion: (QuestionItem) -> Unit,
  onDeleteQuestion: (Long) -> Unit,
  onStartQuiz: (QuizConfig) -> Unit,
  onSelectQuizAnswer: (Long, String) -> Unit,
  onNavigateQuizQuestion: (Int) -> Unit,
  onSubmitQuiz: () -> Unit,
  onViewAttempt: (QuizAttemptItem) -> Unit,
  onSelfGradeEssay: (Long, Boolean) -> Unit,
  onDeleteAttempt: (Long) -> Unit,
  onCloseQuizOrResult: () -> Unit,
) {
  var editingQuestion by remember { mutableStateOf<QuestionItem?>(null) }
  var showNewQuestionDialog by remember { mutableStateOf(false) }

  BackHandler(enabled = uiState.quizMode != QuizMode.BANK_AND_SETUP) {
    onCloseQuizOrResult()
  }

  when (uiState.quizMode) {
    QuizMode.TAKING_QUIZ -> {
      ActiveQuizRunner(
        uiState = uiState,
        onSelectAnswer = onSelectQuizAnswer,
        onNavigate = onNavigateQuizQuestion,
        onSubmit = onSubmitQuiz,
        onCancel = onCloseQuizOrResult,
      )
    }

    QuizMode.VIEWING_RESULT -> {
      val attempt = uiState.viewedAttempt
      if (attempt != null) {
        QuizResultView(
          attempt = attempt,
          onSelfGradeEssay = onSelfGradeEssay,
          onBack = onCloseQuizOrResult,
        )
      }
    }

    QuizMode.BANK_AND_SETUP -> {
      var filterCourseId by remember { mutableStateOf<Long?>(null) }
      var filterType by remember { mutableStateOf<QuestionType?>(null) }

      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        QuizSetupCard(
          courses = uiState.snapshot.courses,
          totalAvailableQuestions = uiState.snapshot.questions.size,
          onStartQuiz = onStartQuiz,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = localized(LocalizedText("بانک سؤال (${uiState.snapshot.questions.size})", "Question Bank (${uiState.snapshot.questions.size})")),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = localized(LocalizedText("۵ نوع سؤال: تستی، صحیح/غلط، کوتاه، تشریحی، جای‌خالی", "5 types: MCQ, T/F, Short, Essay, Fill-blank")),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Button(
            onClick = { showNewQuestionDialog = true },
            modifier = Modifier.testTag("add_question_button"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(4.dp))
            Text(localized(LocalizedText("سؤال جدید", "Add Question")))
          }
        }

        // Filters
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          FilterChip(
            selected = filterType == null,
            onClick = { filterType = null },
            label = { Text(localized(LocalizedText("همه انواع", "All Types"))) },
          )
          QuestionType.entries.forEach { qType ->
            FilterChip(
              selected = filterType == qType,
              onClick = { filterType = qType },
              label = { Text(localized(qType.label)) },
            )
          }
        }

        if (uiState.snapshot.courses.isNotEmpty()) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            FilterChip(
              selected = filterCourseId == null,
              onClick = { filterCourseId = null },
              label = { Text(localized(LocalizedText("همه دروس", "All Courses"))) },
            )
            uiState.snapshot.courses.forEach { course ->
              FilterChip(
                selected = filterCourseId == course.id,
                onClick = { filterCourseId = course.id },
                label = { Text(course.name) },
              )
            }
          }
        }

        val visibleQuestions = uiState.snapshot.questions.filter { q ->
          (filterCourseId == null || q.courseId == filterCourseId) &&
            (filterType == null || q.questionType == filterType)
        }

        if (visibleQuestions.isEmpty()) {
          EmptyStatePanel(
            icon = Icons.Rounded.Quiz,
            title = LocalizedText("سؤالی ثبت نشده است", "No Questions in Bank"),
            description = LocalizedText(
              "سؤال‌های امتحانی خود را در ۵ قالب مختلف اضافه کنید و آزمون بسازید.",
              "Add practice questions in 5 formats and build custom timed quizzes.",
            ),
          )
        } else {
          visibleQuestions.forEach { question ->
            val courseName = uiState.snapshot.courses.firstOrNull { it.id == question.courseId }?.name
            StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
              ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                      color = MaterialTheme.colorScheme.primaryContainer,
                      shape = RoundedCornerShape(6.dp),
                    ) {
                      Text(
                        text = localized(question.questionType.label),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                      )
                    }
                    Surface(
                      color = MaterialTheme.colorScheme.secondaryContainer,
                      shape = RoundedCornerShape(6.dp),
                    ) {
                      Text(
                        text = localized(question.difficulty.label),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                      )
                    }
                    if (courseName != null) {
                      Text(
                        text = courseName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                      )
                    }
                  }
                  Text(question.prompt, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                  if (question.topic.isNotBlank()) {
                    Text(
                      text = localized(LocalizedText("مبحث: ${question.topic} • ${question.points} نمره", "Topic: ${question.topic} • ${question.points} pts")),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                Row {
                  IconButton(onClick = { editingQuestion = question }, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Rounded.Edit, contentDescription = localized(LocalizedText("ویرایش", "Edit")))
                  }
                  IconButton(onClick = { onDeleteQuestion(question.id) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Rounded.Delete, contentDescription = localized(LocalizedText("حذف", "Delete")))
                  }
                }
              }
            }
          }
        }

        // Quiz History
        if (uiState.snapshot.quizAttempts.isNotEmpty()) {
          Spacer(modifier = Modifier.height(6.dp))
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
              text = localized(LocalizedText("تاریخچه آزمون‌ها", "Quiz Attempt History")),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
          }
          uiState.snapshot.quizAttempts.forEach { attempt ->
            Card(
              modifier = Modifier
                .fillMaxWidth()
                .clickable { onViewAttempt(attempt) }
                .testTag("quiz_attempt_${attempt.id}"),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(attempt.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                  Text(
                    text = localized(
                      LocalizedText(
                        "${attempt.scorePercentage}% • ${attempt.correctCount}/${attempt.totalQuestions} صحیح • ${attempt.durationSeconds} ثانیه",
                        "${attempt.scorePercentage}% • ${attempt.correctCount}/${attempt.totalQuestions} correct • ${attempt.durationSeconds}s",
                      ),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                IconButton(onClick = { onDeleteAttempt(attempt.id) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                  Icon(Icons.Rounded.Delete, contentDescription = localized(LocalizedText("حذف", "Delete")))
                }
              }
            }
          }
        }
      }
    }
  }

  if (showNewQuestionDialog || editingQuestion != null) {
    QuestionEditorDialog(
      initial = editingQuestion,
      courses = uiState.snapshot.courses,
      onDismiss = {
        showNewQuestionDialog = false
        editingQuestion = null
      },
      onSave = { saved ->
        onSaveQuestion(saved)
        showNewQuestionDialog = false
        editingQuestion = null
      },
    )
  }
}

@Composable
private fun QuizSetupCard(
  courses: List<StudyCourseRef>,
  totalAvailableQuestions: Int,
  onStartQuiz: (QuizConfig) -> Unit,
) {
  var title by remember { mutableStateOf("") }
  var selectedCourseId by remember { mutableStateOf<Long?>(null) }
  var topicFilter by remember { mutableStateOf("") }
  var difficultyFilter by remember { mutableStateOf<QuestionDifficulty?>(null) }
  var countText by remember { mutableStateOf("10") }
  var timeLimitText by remember { mutableStateOf("10") }
  var randomize by remember { mutableStateOf(true) }

  StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(
        text = localized(LocalizedText("آزمون‌ساز زمان‌دار", "Timed Quiz Builder")),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
      OutlinedTextField(
        value = title,
        onValueChange = { title = it },
        label = { Text(localized(LocalizedText("عنوان آزمون (اختیاری)", "Quiz Title (optional)"))) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = countText,
          onValueChange = { countText = it.filter(Char::isDigit) },
          label = { Text(localized(LocalizedText("تعداد سؤال", "Questions"))) },
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
          value = timeLimitText,
          onValueChange = { timeLimitText = it.filter(Char::isDigit) },
          label = { Text(localized(LocalizedText("زمان (دقیقه)", "Time (min)"))) },
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
      }
      OutlinedTextField(
        value = topicFilter,
        onValueChange = { topicFilter = it },
        label = { Text(localized(LocalizedText("فیلتر مبحث (اختیاری)", "Topic filter (optional)"))) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      if (courses.isNotEmpty()) {
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          FilterChip(
            selected = selectedCourseId == null,
            onClick = { selectedCourseId = null },
            label = { Text(localized(LocalizedText("همه دروس", "All Courses"))) },
          )
          courses.forEach { course ->
            FilterChip(
              selected = selectedCourseId == course.id,
              onClick = { selectedCourseId = course.id },
              label = { Text(course.name) },
            )
          }
        }
      }
      Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        FilterChip(
          selected = difficultyFilter == null,
          onClick = { difficultyFilter = null },
          label = { Text(localized(LocalizedText("همه سطوح", "Any Difficulty"))) },
        )
        QuestionDifficulty.entries.forEach { diff ->
          FilterChip(
            selected = difficultyFilter == diff,
            onClick = { difficultyFilter = diff },
            label = { Text(localized(diff.label)) },
          )
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(localized(LocalizedText("انتخاب تصادفی سؤال‌ها", "Randomize Question Order")), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = randomize, onCheckedChange = { randomize = it })
      }
      Button(
        onClick = {
          onStartQuiz(
            QuizConfig(
              title = title,
              courseId = selectedCourseId,
              topicFilter = topicFilter,
              difficultyFilter = difficultyFilter,
              questionCount = (countText.toIntOrNull() ?: 10).coerceIn(1, 100),
              randomize = randomize,
              timeLimitMinutes = (timeLimitText.toIntOrNull() ?: 10).coerceIn(1, 180),
            ),
          )
        },
        enabled = totalAvailableQuestions > 0,
        modifier = Modifier.fillMaxWidth().testTag("start_quiz_button"),
      ) {
        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
        Spacer(modifier = Modifier.width(6.dp))
        Text(localized(LocalizedText("شروع آزمون", "Start Quiz")))
      }
    }
  }
}

@Composable
private fun ActiveQuizRunner(
  uiState: StudyUiState,
  onSelectAnswer: (Long, String) -> Unit,
  onNavigate: (Int) -> Unit,
  onSubmit: () -> Unit,
  onCancel: () -> Unit,
) {
  val questions = uiState.activeQuizQuestions
  val currentIdx = uiState.activeQuizIndex.coerceIn(0, (questions.size - 1).coerceAtLeast(0))
  val question = questions.getOrNull(currentIdx) ?: return
  val currentAnswer = uiState.activeQuizAnswers[question.id].orEmpty()
  val mins = uiState.activeQuizRemainingSeconds / 60
  val secs = uiState.activeQuizRemainingSeconds % 60
  val timeStr = "%02d:%02d".format(mins, secs)

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedButton(onClick = onCancel) {
        Icon(Icons.Rounded.Close, contentDescription = null)
        Spacer(modifier = Modifier.width(4.dp))
        Text(localized(LocalizedText("انصراف", "Exit")))
      }
      Surface(
        color = if (uiState.activeQuizRemainingSeconds <= 30) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(10.dp),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Rounded.Timer, contentDescription = null)
          Spacer(modifier = Modifier.width(4.dp))
          Text(timeStr, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
      }
    }

    LinearProgressIndicator(
      progress = { if (questions.isNotEmpty()) ((currentIdx + 1).toFloat() / questions.size.toFloat()) else 0f },
      modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
    )

    StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = localized(
            LocalizedText(
              "سؤال ${currentIdx + 1} از ${questions.size} • ${question.questionType.label.fa} • ${question.points} نمره",
              "Question ${currentIdx + 1} of ${questions.size} • ${question.questionType.label.en} • ${question.points} pts",
            ),
          ),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = question.prompt,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )

        when (question.questionType) {
          QuestionType.MULTIPLE_CHOICE -> {
            question.options.forEachIndexed { idx, opt ->
              val selected = currentAnswer == opt
              Surface(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { onSelectAnswer(question.id, opt) }
                  .testTag("quiz_option_$idx"),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  RadioButton(selected = selected, onClick = { onSelectAnswer(question.id, opt) })
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(opt, style = MaterialTheme.typography.bodyMedium)
                }
              }
            }
          }

          QuestionType.TRUE_FALSE -> {
            val tfOptions = listOf("صحیح", "غلط")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              tfOptions.forEach { opt ->
                val selected = currentAnswer == opt
                FilterChip(
                  selected = selected,
                  onClick = { onSelectAnswer(question.id, opt) },
                  label = { Text(opt) },
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }

          QuestionType.SHORT_ANSWER,
          QuestionType.FILL_IN_BLANK,
          -> {
            OutlinedTextField(
              value = currentAnswer,
              onValueChange = { onSelectAnswer(question.id, it) },
              label = { Text(localized(LocalizedText("پاسخ شما", "Your Answer"))) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("quiz_text_answer_input"),
            )
          }

          QuestionType.ESSAY -> {
            OutlinedTextField(
              value = currentAnswer,
              onValueChange = { onSelectAnswer(question.id, it) },
              label = { Text(localized(LocalizedText("پاسخ تشریحی خود را بنویسید", "Write your essay answer"))) },
              minLines = 4,
              modifier = Modifier.fillMaxWidth().testTag("quiz_essay_answer_input"),
            )
          }
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      OutlinedButton(
        onClick = { onNavigate(currentIdx - 1) },
        enabled = currentIdx > 0,
      ) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
        Spacer(modifier = Modifier.width(4.dp))
        Text(localized(LocalizedText("قبلی", "Prev")))
      }

      if (currentIdx < questions.lastIndex) {
        FilledTonalButton(onClick = { onNavigate(currentIdx + 1) }) {
          Text(localized(LocalizedText("بعدی", "Next")))
          Spacer(modifier = Modifier.width(4.dp))
          Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
        }
      } else {
        Button(
          onClick = onSubmit,
          modifier = Modifier.testTag("submit_quiz_button"),
        ) {
          Icon(Icons.Rounded.CheckCircle, contentDescription = null)
          Spacer(modifier = Modifier.width(4.dp))
          Text(localized(LocalizedText("ثبت و تصحیح آزمون", "Submit Quiz")))
        }
      }
    }
  }
}

@Composable
private fun QuizResultView(
  attempt: QuizAttemptItem,
  onSelfGradeEssay: (Long, Boolean) -> Unit,
  onBack: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(attempt.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          TextButton(onClick = onBack, modifier = Modifier.testTag("close_quiz_result_button")) {
            Text(localized(LocalizedText("بازگشت", "Done")))
          }
        }
        Text(
          text = localized(
            LocalizedText(
              "نمره: ${attempt.earnedPoints} از ${attempt.maxPoints} (${attempt.scorePercentage}%)",
              "Score: ${attempt.earnedPoints}/${attempt.maxPoints} (${attempt.scorePercentage}%)",
            ),
          ),
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = localized(
            LocalizedText(
              "${attempt.correctCount} پاسخ صحیح از ${attempt.totalQuestions} سؤال • زمان: ${attempt.durationSeconds} ثانیه",
              "${attempt.correctCount} of ${attempt.totalQuestions} correct • Duration: ${attempt.durationSeconds}s",
            ),
          ),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    attempt.answers.forEachIndexed { idx, rec ->
      StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "${idx + 1}. ${rec.prompt}",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = localized(LocalizedText("پاسخ شما: ${rec.userAnswer.ifBlank { "بی‌پاسخ" }}", "Your answer: ${rec.userAnswer.ifBlank { "Blank" }}")),
            style = MaterialTheme.typography.bodySmall,
            color = if (rec.isCorrect) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
          )
          Text(
            text = localized(LocalizedText("پاسخ صحیح / نمونه: ${rec.correctAnswer}", "Correct / Model answer: ${rec.correctAnswer}")),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
          )
          if (rec.explanation.isNotBlank()) {
            Text(
              text = localized(LocalizedText("توضیح: ${rec.explanation}", "Explanation: ${rec.explanation}")),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (rec.needsSelfReview) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilledTonalButton(onClick = { onSelfGradeEssay(rec.questionId, true) }) {
                Text(localized(LocalizedText("تأیید خودارزیابی (درست)", "Self-mark Correct")))
              }
              OutlinedButton(onClick = { onSelfGradeEssay(rec.questionId, false) }) {
                Text(localized(LocalizedText("نیازمند مرور", "Needs Review")))
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun QuestionEditorDialog(
  initial: QuestionItem?,
  courses: List<StudyCourseRef>,
  onDismiss: () -> Unit,
  onSave: (QuestionItem) -> Unit,
) {
  var prompt by remember { mutableStateOf(initial?.prompt ?: "") }
  var topic by remember { mutableStateOf(initial?.topic ?: "") }
  var selectedCourseId by remember { mutableStateOf(initial?.courseId) }
  var qType by remember { mutableStateOf(initial?.questionType ?: QuestionType.MULTIPLE_CHOICE) }
  var difficulty by remember { mutableStateOf(initial?.difficulty ?: QuestionDifficulty.MEDIUM) }
  var pointsText by remember { mutableStateOf((initial?.points ?: 1.0).toString()) }
  var opt1 by remember { mutableStateOf(initial?.options?.getOrNull(0) ?: "") }
  var opt2 by remember { mutableStateOf(initial?.options?.getOrNull(1) ?: "") }
  var opt3 by remember { mutableStateOf(initial?.options?.getOrNull(2) ?: "") }
  var opt4 by remember { mutableStateOf(initial?.options?.getOrNull(3) ?: "") }
  var correctIdx by remember {
    mutableIntStateOf(
      initial?.let { q -> q.options.indexOf(q.correctAnswer).takeIf { it >= 0 } } ?: 0,
    )
  }
  var textCorrectAnswer by remember { mutableStateOf(initial?.correctAnswer ?: "صحیح") }
  var explanation by remember { mutableStateOf(initial?.explanation ?: "") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        localized(
          if (initial == null) LocalizedText("افزودن سؤال به بانک", "Add Question")
          else LocalizedText("ویرایش سؤال", "Edit Question"),
        ),
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          QuestionType.entries.forEach { t ->
            FilterChip(
              selected = qType == t,
              onClick = {
                qType = t
                if (t == QuestionType.TRUE_FALSE && textCorrectAnswer !in listOf("صحیح", "غلط")) {
                  textCorrectAnswer = "صحیح"
                }
              },
              label = { Text(localized(t.label)) },
              modifier = Modifier.testTag("qtype_${t.name}"),
            )
          }
        }
        OutlinedTextField(
          value = prompt,
          onValueChange = { prompt = it },
          label = { Text(localized(LocalizedText("صورت سؤال", "Question Prompt"))) },
          modifier = Modifier.fillMaxWidth().testTag("question_prompt_input"),
        )
        if (courses.isNotEmpty()) {
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            FilterChip(
              selected = selectedCourseId == null,
              onClick = { selectedCourseId = null },
              label = { Text(localized(LocalizedText("عمومی", "General"))) },
            )
            courses.forEach { course ->
              FilterChip(
                selected = selectedCourseId == course.id,
                onClick = { selectedCourseId = course.id },
                label = { Text(course.name) },
              )
            }
          }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = topic,
            onValueChange = { topic = it },
            label = { Text(localized(LocalizedText("مبحث", "Topic"))) },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = pointsText,
            onValueChange = { pointsText = it.filter { ch -> ch.isDigit() || ch == '.' } },
            label = { Text(localized(LocalizedText("نمره", "Pts"))) },
            singleLine = true,
            modifier = Modifier.width(84.dp),
          )
        }

        when (qType) {
          QuestionType.MULTIPLE_CHOICE -> {
            val opts = listOf(opt1, opt2, opt3, opt4)
            listOf(
              opt1 to { v: String -> opt1 = v },
              opt2 to { v: String -> opt2 = v },
              opt3 to { v: String -> opt3 = v },
              opt4 to { v: String -> opt4 = v },
            ).forEachIndexed { idx, (value, setter) ->
              Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = correctIdx == idx, onClick = { correctIdx = idx })
                OutlinedTextField(
                  value = value,
                  onValueChange = setter,
                  label = { Text(localized(LocalizedText("گزینه ${idx + 1}", "Option ${idx + 1}"))) },
                  singleLine = true,
                  modifier = Modifier.weight(1f).testTag("mcq_option_input_$idx"),
                )
              }
            }
            if (opts.none { it.isNotBlank() }) {
              Text(
                text = localized(LocalizedText("گزینه صحیح با دایره انتخاب می‌شود", "Use radio button to mark correct option")),
                style = MaterialTheme.typography.labelSmall,
              )
            }
          }
          QuestionType.TRUE_FALSE -> {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              listOf("صحیح", "غلط").forEach { tf ->
                FilterChip(
                  selected = textCorrectAnswer == tf,
                  onClick = { textCorrectAnswer = tf },
                  label = { Text(tf) },
                )
              }
            }
          }
          QuestionType.SHORT_ANSWER,
          QuestionType.ESSAY,
          QuestionType.FILL_IN_BLANK,
          -> {
            OutlinedTextField(
              value = textCorrectAnswer,
              onValueChange = { textCorrectAnswer = it },
              label = { Text(localized(LocalizedText("پاسخ صحیح / کلیدی", "Correct / Model Answer"))) },
              modifier = Modifier.fillMaxWidth().testTag("question_correct_answer_input"),
            )
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          QuestionDifficulty.entries.forEach { d ->
            FilterChip(
              selected = difficulty == d,
              onClick = { difficulty = d },
              label = { Text(localized(d.label)) },
            )
          }
        }
        OutlinedTextField(
          value = explanation,
          onValueChange = { explanation = it },
          label = { Text(localized(LocalizedText("توضیح پاسخ (اختیاری)", "Explanation (optional)"))) },
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val builtOptions = when (qType) {
            QuestionType.MULTIPLE_CHOICE -> listOf(opt1, opt2, opt3, opt4).map { it.trim() }.filter { it.isNotEmpty() }
            QuestionType.TRUE_FALSE -> listOf("صحیح", "غلط")
            else -> emptyList()
          }
          val finalCorrect = when (qType) {
            QuestionType.MULTIPLE_CHOICE -> listOf(opt1, opt2, opt3, opt4).getOrNull(correctIdx)?.trim().orEmpty()
              .ifBlank { builtOptions.firstOrNull().orEmpty() }
            else -> textCorrectAnswer.trim()
          }
          if (prompt.isNotBlank() && finalCorrect.isNotBlank()) {
            onSave(
              (initial ?: QuestionItem(prompt = prompt, correctAnswer = finalCorrect)).copy(
                courseId = selectedCourseId,
                topic = topic.trim(),
                questionType = qType,
                prompt = prompt.trim(),
                options = builtOptions,
                correctAnswer = finalCorrect,
                explanation = explanation.trim(),
                difficulty = difficulty,
                points = (pointsText.toDoubleOrNull() ?: 1.0).coerceAtLeast(0.5),
              ),
            )
          }
        },
        modifier = Modifier.testTag("save_question_confirm_button"),
      ) {
        Text(localized(LocalizedText("ذخیره سؤال", "Save")))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(localized(LocalizedText("انصراف", "Cancel")))
      }
    },
  )
}
