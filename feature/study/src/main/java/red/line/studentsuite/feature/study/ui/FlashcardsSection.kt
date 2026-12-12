package red.line.studentsuite.feature.study.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.EmptyStatePanel
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.feature.study.domain.CardFilterMode
import red.line.studentsuite.feature.study.domain.FlashcardDeckItem
import red.line.studentsuite.feature.study.domain.FlashcardItem
import red.line.studentsuite.feature.study.domain.ReviewRating
import red.line.studentsuite.feature.study.domain.SpacedRepetitionConfig
import red.line.studentsuite.feature.study.domain.SpacedRepetitionEngine
import red.line.studentsuite.feature.study.domain.StudyCourseRef

private val DECK_COLORS = listOf(
  0xFF7C3AEDL,
  0xFF4F46E5L,
  0xFF0284C7L,
  0xFF059669L,
  0xFFD97706L,
  0xFFE11D48L,
)

@Composable
fun FlashcardsSection(
  uiState: StudyUiState,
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
) {
  var editingDeck by remember { mutableStateOf<FlashcardDeckItem?>(null) }
  var showNewDeckDialog by remember { mutableStateOf(false) }
  var editingCard by remember { mutableStateOf<FlashcardItem?>(null) }
  var showNewCardDialog by remember { mutableStateOf(false) }
  var showSpacedConfigDialog by remember { mutableStateOf(false) }

  val selectedDeck = uiState.selectedDeck

  if (selectedDeck == null) {
    // Deck Library
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = localized(LocalizedText("دسته‌های فلش‌کارت", "Flashcard Decks")),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = localized(
              LocalizedText(
                "${uiState.snapshot.decks.size} دسته • ${uiState.analytics.dueCardsCount} کارت موعد مرور",
                "${uiState.snapshot.decks.size} decks • ${uiState.analytics.dueCardsCount} cards due",
              ),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          IconButton(
            onClick = { showSpacedConfigDialog = true },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("spaced_config_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Tune,
              contentDescription = localized(LocalizedText("تنظیمات مرور فاصله‌دار", "Spaced Repetition Settings")),
            )
          }
          Button(
            onClick = { showNewDeckDialog = true },
            modifier = Modifier.testTag("add_deck_button"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(4.dp))
            Text(localized(LocalizedText("دسته جدید", "New Deck")))
          }
        }
      }

      if (uiState.snapshot.decks.isEmpty()) {
        EmptyStatePanel(
          icon = Icons.Rounded.School,
          title = LocalizedText("هنوز دسته فلش‌کارتی ندارید", "No Flashcard Decks Yet"),
          description = LocalizedText(
            "برای درس‌های خود دسته بسازید و کارت‌های دوطرفه با تصویر و فرمول اضافه کنید.",
            "Create decks linked to your courses and add front/back cards with formulas and images.",
          ),
        )
      } else {
        val now = System.currentTimeMillis()
        uiState.snapshot.decks.forEach { deck ->
          val deckCards = uiState.snapshot.flashcards.filter { it.deckId == deck.id }
          val dueCount = deckCards.count { it.isDue(now) }
          val courseName = uiState.snapshot.courses.firstOrNull { it.id == deck.courseId }?.name
          DeckItemCard(
            deck = deck,
            courseName = courseName,
            totalCards = deckCards.size,
            dueCount = dueCount,
            onOpen = { onSelectDeck(deck.id) },
            onEdit = { editingDeck = deck },
            onDelete = { onDeleteDeck(deck.id) },
            onToggleScheduler = { onSetDeckSchedulerEnabled(deck.id, it) },
          )
        }
      }
    }
  } else if (uiState.isReviewingDeck) {
    // Active Flashcard Review Player
    FlashcardReviewPlayer(
      deck = selectedDeck,
      queue = uiState.reviewQueue,
      currentIndex = uiState.reviewIndex,
      isFlipped = uiState.isCardFlipped,
      reviewedCount = uiState.reviewedInSessionCount,
      spacedConfig = uiState.spacedRepetitionConfig,
      onFlip = onFlipCard,
      onNavigate = onNavigateReview,
      onRate = onRateCard,
      onToggleFlags = { card ->
        onToggleCardFlags(card.id, !card.isDifficult, card.isImportant)
      },
      onToggleImportant = { card ->
        onToggleCardFlags(card.id, card.isDifficult, !card.isImportant)
      },
      onExit = onStopReview,
    )
  } else {
    // Deck Detail & Cards List
    BackHandler { onSelectDeck(null) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            IconButton(
              onClick = { onSelectDeck(null) },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("deck_back_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = localized(LocalizedText("بازگشت به دسته‌ها", "Back to decks")),
              )
            }
            Column {
              Text(
                text = selectedDeck.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              if (selectedDeck.description.isNotBlank()) {
                Text(
                  text = selectedDeck.description,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = localized(
                if (selectedDeck.schedulerEnabled) LocalizedText("مرور فاصله‌دار", "Spaced")
                else LocalizedText("مرور دستی", "Manual"),
              ),
              style = MaterialTheme.typography.labelSmall,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Switch(
              checked = selectedDeck.schedulerEnabled,
              onCheckedChange = { onSetDeckSchedulerEnabled(selectedDeck.id, it) },
            )
          }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = onStartReview,
            modifier = Modifier.weight(1f).testTag("start_flashcard_review_button"),
          ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text(localized(LocalizedText("شروع مرور (${uiState.deckCards.size})", "Start Review (${uiState.deckCards.size})")))
          }
          FilledTonalButton(
            onClick = { showNewCardDialog = true },
            modifier = Modifier.testTag("add_flashcard_button"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(4.dp))
            Text(localized(LocalizedText("کارت جدید", "Add Card")))
          }
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CardFilterMode.entries.forEach { mode ->
          FilterChip(
            selected = uiState.cardFilterMode == mode,
            onClick = { onSetCardFilter(mode) },
            label = { Text(localized(mode.label)) },
            modifier = Modifier.testTag("card_filter_${mode.name}"),
          )
        }
      }

      if (uiState.deckCards.isEmpty()) {
        EmptyStatePanel(
          icon = Icons.Rounded.Flip,
          title = LocalizedText("کارتی در این فیلتر یافت نشد", "No Cards in This Filter"),
          description = LocalizedText(
            "با دکمه «کارت جدید» رو و پشت کارت، فرمول و تصویر اضافه کنید.",
            "Tap Add Card to create flashcards with Persian/English text, formulas, or local images.",
          ),
        )
      } else {
        uiState.deckCards.forEach { card ->
          FlashcardSummaryRow(
            card = card,
            onEdit = { editingCard = card },
            onDelete = { onDeleteCard(card) },
            onToggleDifficult = { onToggleCardFlags(card.id, !card.isDifficult, card.isImportant) },
            onToggleImportant = { onToggleCardFlags(card.id, card.isDifficult, !card.isImportant) },
          )
        }
      }
    }
  }

  if (showNewDeckDialog || editingDeck != null) {
    DeckEditorDialog(
      initial = editingDeck,
      courses = uiState.snapshot.courses,
      onDismiss = {
        showNewDeckDialog = false
        editingDeck = null
      },
      onSave = { saved ->
        onSaveDeck(saved)
        showNewDeckDialog = false
        editingDeck = null
      },
    )
  }

  if ((showNewCardDialog || editingCard != null) && selectedDeck != null) {
    FlashcardEditorDialog(
      deckId = selectedDeck.id,
      initial = editingCard,
      onImportImageUri = onImportCardImageUri,
      onDismiss = {
        showNewCardDialog = false
        editingCard = null
      },
      onSave = { saved ->
        onSaveCard(saved)
        showNewCardDialog = false
        editingCard = null
      },
    )
  }

  if (showSpacedConfigDialog) {
    SpacedRepetitionConfigDialog(
      config = uiState.spacedRepetitionConfig,
      onDismiss = { showSpacedConfigDialog = false },
      onSave = { updated ->
        onUpdateSpacedConfig(updated)
        showSpacedConfigDialog = false
      },
    )
  }
}

@Composable
private fun DeckItemCard(
  deck: FlashcardDeckItem,
  courseName: String?,
  totalCards: Int,
  dueCount: Int,
  onOpen: () -> Unit,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
  onToggleScheduler: (Boolean) -> Unit,
) {
  Card(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onOpen)
      .testTag("deck_card_${deck.id}"),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier
          .size(12.dp, 54.dp)
          .clip(RoundedCornerShape(6.dp))
          .background(Color(deck.colorHex)),
      )
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = deck.title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          if (courseName != null) {
            Surface(
              color = MaterialTheme.colorScheme.secondaryContainer,
              shape = RoundedCornerShape(8.dp),
            ) {
              Text(
                text = courseName,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
              )
            }
          }
          Text(
            text = localized(
              LocalizedText(
                "$totalCards کارت • $dueCount آماده مرور",
                "$totalCards cards • $dueCount due",
              ),
            ),
            style = MaterialTheme.typography.labelSmall,
            color = if (dueCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Text(
          text = localized(
            if (deck.schedulerEnabled) LocalizedText("زمان‌بند فاصله‌دار فعال", "Spaced Scheduler On")
            else LocalizedText("حالت مرور دستی", "Manual Review Mode"),
          ),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Column(horizontalAlignment = Alignment.End) {
        Row {
          IconButton(onClick = onEdit, modifier = Modifier.minimumInteractiveComponentSize()) {
            Icon(Icons.Rounded.Edit, contentDescription = localized(LocalizedText("ویرایش", "Edit")))
          }
          IconButton(onClick = onDelete, modifier = Modifier.minimumInteractiveComponentSize()) {
            Icon(Icons.Rounded.Delete, contentDescription = localized(LocalizedText("حذف", "Delete")))
          }
        }
        Switch(
          checked = deck.schedulerEnabled,
          onCheckedChange = onToggleScheduler,
        )
      }
    }
  }
}

@Composable
private fun FlashcardSummaryRow(
  card: FlashcardItem,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
  onToggleDifficult: () -> Unit,
  onToggleImportant: () -> Unit,
) {
  StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(card.frontText, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(
          text = card.backText,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (card.formulaText.isNotBlank()) {
          Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = card.formulaText,
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }
        if (!card.imagePath.isNullOrBlank()) {
          LocalStudyImage(
            path = card.imagePath,
            contentDescription = card.frontText,
            modifier = Modifier
              .fillMaxWidth()
              .height(110.dp)
              .clip(RoundedCornerShape(10.dp)),
          )
        }
      }
      Column(horizontalAlignment = Alignment.End) {
        Row {
          IconButton(onClick = onToggleDifficult, modifier = Modifier.minimumInteractiveComponentSize()) {
            Icon(
              imageVector = Icons.Rounded.Flag,
              contentDescription = localized(LocalizedText("نشان سخت", "Mark difficult")),
              tint = if (card.isDifficult) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
            )
          }
          IconButton(onClick = onToggleImportant, modifier = Modifier.minimumInteractiveComponentSize()) {
            Icon(
              imageVector = Icons.Rounded.Star,
              contentDescription = localized(LocalizedText("نشان مهم", "Mark important")),
              tint = if (card.isImportant) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline,
            )
          }
        }
        Row {
          IconButton(onClick = onEdit, modifier = Modifier.minimumInteractiveComponentSize()) {
            Icon(Icons.Rounded.Edit, contentDescription = localized(LocalizedText("ویرایش", "Edit")))
          }
          IconButton(onClick = onDelete, modifier = Modifier.minimumInteractiveComponentSize()) {
            Icon(Icons.Rounded.Delete, contentDescription = localized(LocalizedText("حذف", "Delete")))
          }
        }
      }
    }
  }
}

@Composable
private fun FlashcardReviewPlayer(
  deck: FlashcardDeckItem,
  queue: List<FlashcardItem>,
  currentIndex: Int,
  isFlipped: Boolean,
  reviewedCount: Int,
  spacedConfig: SpacedRepetitionConfig,
  onFlip: () -> Unit,
  onNavigate: (Int) -> Unit,
  onRate: (ReviewRating) -> Unit,
  onToggleFlags: (FlashcardItem) -> Unit,
  onToggleImportant: (FlashcardItem) -> Unit,
  onExit: () -> Unit,
) {
  val card = queue.getOrNull(currentIndex) ?: return
  val remaining = (queue.size - reviewedCount).coerceAtLeast(0)
  BackHandler { onExit() }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedButton(onClick = onExit, modifier = Modifier.testTag("exit_review_button")) {
        Icon(Icons.Rounded.Close, contentDescription = null)
        Spacer(modifier = Modifier.width(4.dp))
        Text(localized(LocalizedText("پایان مرور", "Exit Review")))
      }
      Text(
        text = localized(
          LocalizedText(
            "مرور شده: $reviewedCount • باقی‌مانده: $remaining",
            "Reviewed: $reviewedCount • Left: $remaining",
          ),
        ),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
      )
    }

    LinearProgressIndicator(
      progress = { if (queue.isNotEmpty()) ((currentIndex + 1).toFloat() / queue.size.toFloat()) else 0f },
      modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
    )

    Card(
      modifier = Modifier
        .fillMaxWidth()
        .clickable(onClick = onFlip)
        .testTag("flashcard_flip_surface"),
      colors = CardDefaults.cardColors(
        containerColor = if (isFlipped) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
      ),
      shape = RoundedCornerShape(20.dp),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = localized(
              if (isFlipped) LocalizedText("پشت کارت (پاسخ)", "Back (Answer)")
              else LocalizedText("روی کارت (پرسش)", "Front (Prompt)"),
            ),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
          )
          Row {
            IconButton(onClick = { onToggleFlags(card) }, modifier = Modifier.minimumInteractiveComponentSize()) {
              Icon(
                Icons.Rounded.Flag,
                contentDescription = localized(LocalizedText("سخت", "Difficult")),
                tint = if (card.isDifficult) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            IconButton(onClick = { onToggleImportant(card) }, modifier = Modifier.minimumInteractiveComponentSize()) {
              Icon(
                Icons.Rounded.Star,
                contentDescription = localized(LocalizedText("مهم", "Important")),
                tint = if (card.isImportant) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        Text(
          text = if (isFlipped) card.backText else card.frontText,
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center,
        )

        if (isFlipped && card.formulaText.isNotBlank()) {
          Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            shape = RoundedCornerShape(10.dp),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.Rounded.Functions, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = card.formulaText,
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
              )
            }
          }
        }

        if (!card.imagePath.isNullOrBlank()) {
          LocalStudyImage(
            path = card.imagePath,
            contentDescription = card.frontText,
            contentScale = ContentScale.Fit,
            modifier = Modifier
              .fillMaxWidth()
              .height(170.dp)
              .clip(RoundedCornerShape(12.dp)),
          )
        }

        AssistChip(
          onClick = onFlip,
          label = {
            Text(
              localized(
                if (isFlipped) LocalizedText("لمس برای روی کارت", "Tap to see front")
                else LocalizedText("لمس برای مشاهده پاسخ", "Tap to reveal answer"),
              ),
            )
          },
          leadingIcon = { Icon(Icons.Rounded.Flip, contentDescription = null) },
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedButton(
        onClick = { onNavigate(-1) },
        enabled = currentIndex > 0,
        modifier = Modifier.testTag("flashcard_prev_button"),
      ) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
        Spacer(modifier = Modifier.width(4.dp))
        Text(localized(LocalizedText("قبلی", "Prev")))
      }
      Text(
        text = "${currentIndex + 1} / ${queue.size}",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
      )
      OutlinedButton(
        onClick = { onNavigate(1) },
        enabled = currentIndex < queue.lastIndex,
        modifier = Modifier.testTag("flashcard_next_button"),
      ) {
        Text(localized(LocalizedText("بعدی", "Next")))
        Spacer(modifier = Modifier.width(4.dp))
        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
      }
    }

    AnimatedVisibility(visible = isFlipped) {
      if (deck.schedulerEnabled) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = localized(LocalizedText("ارزیابی مرور فاصله‌دار:", "Rate recall (spaced repetition):")),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            ReviewRating.entries.forEach { rating ->
              val nextLbl = SpacedRepetitionEngine.previewIntervalLabel(card, rating, spacedConfig)
              FilledTonalButton(
                onClick = { onRate(rating) },
                modifier = Modifier.weight(1f).testTag("rate_${rating.name}"),
              ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  Text(localized(rating.label), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                  Text(localized(nextLbl), style = MaterialTheme.typography.labelSmall)
                }
              }
            }
          }
        }
      } else {
        Button(
          onClick = { onRate(ReviewRating.MEDIUM) },
          modifier = Modifier.fillMaxWidth().testTag("manual_mark_reviewed_button"),
        ) {
          Text(localized(LocalizedText("ثبت مرور (حالت دستی) و کارت بعدی", "Mark Reviewed (Manual) & Next")))
        }
      }
    }
  }
}

@Composable
private fun DeckEditorDialog(
  initial: FlashcardDeckItem?,
  courses: List<StudyCourseRef>,
  onDismiss: () -> Unit,
  onSave: (FlashcardDeckItem) -> Unit,
) {
  var title by remember { mutableStateOf(initial?.title ?: "") }
  var description by remember { mutableStateOf(initial?.description ?: "") }
  var selectedCourseId by remember { mutableStateOf(initial?.courseId) }
  var colorHex by remember { mutableLongStateOf(initial?.colorHex ?: DECK_COLORS.first()) }
  var schedulerEnabled by remember { mutableStateOf(initial?.schedulerEnabled ?: true) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        localized(
          if (initial == null) LocalizedText("دسته فلش‌کارت جدید", "New Flashcard Deck")
          else LocalizedText("ویرایش دسته فلش‌کارت", "Edit Flashcard Deck"),
        ),
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text(localized(LocalizedText("عنوان دسته", "Deck Title"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("deck_title_input"),
        )
        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text(localized(LocalizedText("توضیحات", "Description"))) },
          modifier = Modifier.fillMaxWidth(),
        )
        if (courses.isNotEmpty()) {
          Text(localized(LocalizedText("درس مرتبط:", "Course:")), style = MaterialTheme.typography.labelMedium)
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            FilterChip(
              selected = selectedCourseId == null,
              onClick = { selectedCourseId = null },
              label = { Text(localized(LocalizedText("بدون درس", "None"))) },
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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          DECK_COLORS.forEach { hex ->
            Box(
              modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(Color(hex))
                .clickable { colorHex = hex },
              contentAlignment = Alignment.Center,
            ) {
              if (colorHex == hex) {
                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Color.White))
              }
            }
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(localized(LocalizedText("مرور فاصله‌دار هوشمند", "Spaced Repetition")), style = MaterialTheme.typography.bodyMedium)
          Switch(checked = schedulerEnabled, onCheckedChange = { schedulerEnabled = it })
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (title.isNotBlank()) {
            onSave(
              (initial ?: FlashcardDeckItem(title = title)).copy(
                title = title.trim(),
                description = description.trim(),
                courseId = selectedCourseId,
                colorHex = colorHex,
                schedulerEnabled = schedulerEnabled,
              ),
            )
          }
        },
        modifier = Modifier.testTag("save_deck_confirm_button"),
      ) {
        Text(localized(LocalizedText("ذخیره", "Save")))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(localized(LocalizedText("انصراف", "Cancel")))
      }
    },
  )
}

@Composable
private fun FlashcardEditorDialog(
  deckId: Long,
  initial: FlashcardItem?,
  onImportImageUri: suspend (Uri) -> String?,
  onDismiss: () -> Unit,
  onSave: (FlashcardItem) -> Unit,
) {
  var front by remember { mutableStateOf(initial?.frontText ?: "") }
  var back by remember { mutableStateOf(initial?.backText ?: "") }
  var formula by remember { mutableStateOf(initial?.formulaText ?: "") }
  var imagePath by remember { mutableStateOf(initial?.imagePath) }
  var isDifficult by remember { mutableStateOf(initial?.isDifficult ?: false) }
  var isImportant by remember { mutableStateOf(initial?.isImportant ?: false) }
  val scope = rememberCoroutineScope()

  val picker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    if (uri != null) {
      scope.launch {
        onImportImageUri(uri)?.let { copied -> imagePath = copied }
      }
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        localized(
          if (initial == null) LocalizedText("ساخت فلش‌کارت", "New Flashcard")
          else LocalizedText("ویرایش فلش‌کارت", "Edit Flashcard"),
        ),
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = front,
          onValueChange = { front = it },
          label = { Text(localized(LocalizedText("روی کارت (پرسش / واژه)", "Front (Prompt / Term)"))) },
          modifier = Modifier.fillMaxWidth().testTag("flashcard_front_input"),
        )
        OutlinedTextField(
          value = back,
          onValueChange = { back = it },
          label = { Text(localized(LocalizedText("پشت کارت (پاسخ / توضیح)", "Back (Answer / Meaning)"))) },
          modifier = Modifier.fillMaxWidth().testTag("flashcard_back_input"),
        )
        OutlinedTextField(
          value = formula,
          onValueChange = { formula = it },
          label = { Text(localized(LocalizedText("فرمول ریاضی (اختیاری)", "Formula (optional)"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedButton(
            onClick = {
              picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
          ) {
            Icon(Icons.Rounded.Image, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text(localized(LocalizedText("تصویر کارت", "Card Image")))
          }
          if (!imagePath.isNullOrBlank()) {
            TextButton(onClick = { imagePath = null }) {
              Text(localized(LocalizedText("حذف تصویر", "Remove")))
            }
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          FilterChip(
            selected = isDifficult,
            onClick = { isDifficult = !isDifficult },
            label = { Text(localized(LocalizedText("کارت سخت", "Difficult"))) },
          )
          FilterChip(
            selected = isImportant,
            onClick = { isImportant = !isImportant },
            label = { Text(localized(LocalizedText("مهم", "Important"))) },
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (front.isNotBlank() && back.isNotBlank()) {
            onSave(
              (initial ?: FlashcardItem(deckId = deckId, frontText = front, backText = back)).copy(
                deckId = deckId,
                frontText = front.trim(),
                backText = back.trim(),
                formulaText = formula.trim(),
                imagePath = imagePath,
                isDifficult = isDifficult,
                isImportant = isImportant,
              ),
            )
          }
        },
        modifier = Modifier.testTag("save_flashcard_confirm_button"),
      ) {
        Text(localized(LocalizedText("ذخیره", "Save")))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(localized(LocalizedText("انصراف", "Cancel")))
      }
    },
  )
}

@Composable
private fun SpacedRepetitionConfigDialog(
  config: SpacedRepetitionConfig,
  onDismiss: () -> Unit,
  onSave: (SpacedRepetitionConfig) -> Unit,
) {
  var againMin by remember { mutableStateOf(config.againDelayMinutes.toString()) }
  var hardDays by remember { mutableStateOf(config.hardIntervalDays.toString()) }
  var mediumDays by remember { mutableStateOf(config.mediumIntervalDays.toString()) }
  var easyDays by remember { mutableStateOf(config.easyIntervalDays.toString()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(localized(LocalizedText("قوانین زمان‌بندی فاصله‌دار", "Spaced Repetition Rules"))) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = againMin,
          onValueChange = { againMin = it.filter(Char::isDigit) },
          label = { Text(localized(LocalizedText("تاخیر «دوباره» (دقیقه)", "Again delay (minutes)"))) },
          singleLine = true,
        )
        OutlinedTextField(
          value = hardDays,
          onValueChange = { hardDays = it.filter(Char::isDigit) },
          label = { Text(localized(LocalizedText("فاصله پایه «سخت» (روز)", "Hard base (days)"))) },
          singleLine = true,
        )
        OutlinedTextField(
          value = mediumDays,
          onValueChange = { mediumDays = it.filter(Char::isDigit) },
          label = { Text(localized(LocalizedText("فاصله پایه «متوسط» (روز)", "Medium base (days)"))) },
          singleLine = true,
        )
        OutlinedTextField(
          value = easyDays,
          onValueChange = { easyDays = it.filter(Char::isDigit) },
          label = { Text(localized(LocalizedText("فاصله پایه «آسان» (روز)", "Easy base (days)"))) },
          singleLine = true,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(
            config.copy(
              againDelayMinutes = againMin.toIntOrNull()?.coerceIn(1, 1440) ?: 10,
              hardIntervalDays = hardDays.toIntOrNull()?.coerceIn(1, 30) ?: 1,
              mediumIntervalDays = mediumDays.toIntOrNull()?.coerceIn(1, 60) ?: 3,
              easyIntervalDays = easyDays.toIntOrNull()?.coerceIn(2, 90) ?: 6,
            ),
          )
        },
      ) {
        Text(localized(LocalizedText("اعمال قوانین", "Apply")))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(localized(LocalizedText("بستن", "Close")))
      }
    },
  )
}
