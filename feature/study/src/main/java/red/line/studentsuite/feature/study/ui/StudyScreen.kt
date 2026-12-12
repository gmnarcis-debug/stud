package red.line.studentsuite.feature.study.ui

import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.SectionHeader
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.feature.study.domain.CardFilterMode
import red.line.studentsuite.feature.study.domain.FlashcardDeckItem
import red.line.studentsuite.feature.study.domain.FlashcardItem
import red.line.studentsuite.feature.study.domain.QuestionItem
import red.line.studentsuite.feature.study.domain.QuizAttemptItem
import red.line.studentsuite.feature.study.domain.QuizConfig
import red.line.studentsuite.feature.study.domain.ReviewRating
import red.line.studentsuite.feature.study.domain.SpacedRepetitionConfig
import red.line.studentsuite.feature.study.domain.StudySessionItem

@Composable
fun StudyScreen(
  uiState: StudyUiState,
  onSelectTab: (StudyTab) -> Unit,
  onSelectDeck: (Long?) -> Unit,
  onSaveDeck: (FlashcardDeckItem) -> Unit,
  onSetDeckSchedulerEnabled: (Long, Boolean) -> Unit,
  onDeleteDeck: (Long) -> Unit,
  onSetCardFilter: (CardFilterMode) -> Unit,
  onSaveCard: (FlashcardItem) -> Unit,
  onToggleCardFlags: (Long, Boolean, Boolean) -> Unit,
  onDeleteCard: (FlashcardItem) -> Unit,
  onImportCardImageUri: suspend (Uri) -> String?,
  onStartReview: () -> Unit,
  onStopReview: () -> Unit,
  onFlipCard: () -> Unit,
  onNavigateReview: (Int) -> Unit,
  onRateCard: (ReviewRating) -> Unit,
  onUpdateSpacedConfig: (SpacedRepetitionConfig) -> Unit,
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
  onUpdateTimerConfig: (focusMin: Int?, breakMin: Int?, courseId: Long?, topic: String?, goal: String?, notes: String?) -> Unit,
  onSwitchTimerPhase: (TimerPhase) -> Unit,
  onToggleTimer: () -> Unit,
  onResetTimer: () -> Unit,
  onCompleteAndLogTimer: () -> Unit,
  onSaveSession: (StudySessionItem) -> Unit,
  onDeleteSession: (Long) -> Unit,
  onUpdateDailyGoal: (Int) -> Unit,
  onScheduleSessionReminder: (title: String, notes: String, triggerAtMillis: Long, sessionId: Long?) -> Unit,
  onDismissNotice: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("study_screen"),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 880.dp)
        .testTag("study_lazy_column"),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        SectionHeader(
          title = LocalizedText("ابزارهای مطالعه و یادگیری", "Study & Learning Tools"),
          subtitle = LocalizedText(
            "فلش‌کارت فاصله‌دار، آزمون‌ساز ۵گانه و آمار مطالعه",
            "Spaced flashcards, 5-type quiz builder & study analytics",
          ),
        )
      }

      if (uiState.noticeMessage != null) {
        item {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(12.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = localized(uiState.noticeMessage),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
              )
              TextButton(onClick = onDismissNotice) {
                Text(localized(LocalizedText("بستن", "Dismiss")))
              }
            }
          }
        }
      }

      item {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          StudyTab.entries.forEach { tab ->
            FilterChip(
              selected = uiState.selectedTab == tab,
              onClick = { onSelectTab(tab) },
              label = { Text(localized(tab.label)) },
              modifier = Modifier.testTag("study_tab_${tab.name}"),
            )
          }
        }
      }

      item {
        when (uiState.selectedTab) {
          StudyTab.FLASHCARDS -> FlashcardsSection(
            uiState = uiState,
            onSelectDeck = onSelectDeck,
            onSaveDeck = onSaveDeck,
            onSetDeckSchedulerEnabled = onSetDeckSchedulerEnabled,
            onDeleteDeck = onDeleteDeck,
            onSetCardFilter = onSetCardFilter,
            onSaveCard = onSaveCard,
            onToggleCardFlags = onToggleCardFlags,
            onDeleteCard = onDeleteCard,
            onImportCardImageUri = onImportCardImageUri,
            onStartReview = onStartReview,
            onStopReview = onStopReview,
            onFlipCard = onFlipCard,
            onNavigateReview = onNavigateReview,
            onRateCard = onRateCard,
            onUpdateSpacedConfig = onUpdateSpacedConfig,
          )

          StudyTab.QUIZZES -> QuizzesSection(
            uiState = uiState,
            onSaveQuestion = onSaveQuestion,
            onDeleteQuestion = onDeleteQuestion,
            onStartQuiz = onStartQuiz,
            onSelectQuizAnswer = onSelectQuizAnswer,
            onNavigateQuizQuestion = onNavigateQuizQuestion,
            onSubmitQuiz = onSubmitQuiz,
            onViewAttempt = onViewAttempt,
            onSelfGradeEssay = onSelfGradeEssay,
            onDeleteAttempt = onDeleteAttempt,
            onCloseQuizOrResult = onCloseQuizOrResult,
          )

          StudyTab.PLANNER_STATS -> StudyTimerAndAnalyticsSection(
            uiState = uiState,
            onUpdateTimerConfig = onUpdateTimerConfig,
            onSwitchTimerPhase = onSwitchTimerPhase,
            onToggleTimer = onToggleTimer,
            onResetTimer = onResetTimer,
            onCompleteAndLogTimer = onCompleteAndLogTimer,
            onSaveSession = onSaveSession,
            onDeleteSession = onDeleteSession,
            onUpdateDailyGoal = onUpdateDailyGoal,
            onScheduleSessionReminder = onScheduleSessionReminder,
          )
        }
      }
    }
  }
}
