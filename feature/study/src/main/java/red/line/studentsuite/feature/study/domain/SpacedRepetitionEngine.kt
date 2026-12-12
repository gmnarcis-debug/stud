package red.line.studentsuite.feature.study.domain

import kotlin.math.max
import kotlin.math.roundToInt
import red.line.studentsuite.core.common.model.LocalizedText

object SpacedRepetitionEngine {
  private const val MILLIS_PER_MINUTE = 60_000L
  private const val MILLIS_PER_DAY = 86_400_000L
  private const val MIN_EASE_FACTOR = 1.3

  /**
   * Rule-based deterministic offline spaced repetition scheduler (no AI).
   */
  fun computeNextReview(
    card: FlashcardItem,
    rating: ReviewRating,
    config: SpacedRepetitionConfig = SpacedRepetitionConfig(),
    nowMillis: Long = System.currentTimeMillis(),
  ): FlashcardItem {
    val q = rating.quality.toDouble()
    val updatedEase = max(
      MIN_EASE_FACTOR,
      card.easeFactor + (0.1 - (5.0 - q) * (0.08 + (5.0 - q) * 0.02)),
    )

    return when (rating) {
      ReviewRating.AGAIN -> {
        val nextAt = nowMillis + config.againDelayMinutes.coerceAtLeast(1) * MILLIS_PER_MINUTE
        card.copy(
          intervalDays = 0,
          easeFactor = updatedEase,
          repetitions = 0,
          nextReviewAtMillis = nextAt,
          lastReviewedAtMillis = nowMillis,
          totalReviews = card.totalReviews + 1,
        )
      }
      ReviewRating.HARD -> {
        val nextDays = if (card.repetitions == 0) {
          config.hardIntervalDays.coerceAtLeast(1)
        } else {
          max(config.hardIntervalDays.coerceAtLeast(1), (card.intervalDays * 1.2).roundToInt())
        }
        card.copy(
          intervalDays = nextDays,
          easeFactor = updatedEase,
          repetitions = card.repetitions + 1,
          nextReviewAtMillis = nowMillis + nextDays * MILLIS_PER_DAY,
          lastReviewedAtMillis = nowMillis,
          totalReviews = card.totalReviews + 1,
        )
      }
      ReviewRating.MEDIUM -> {
        val nextDays = when (card.repetitions) {
          0 -> config.mediumIntervalDays.coerceAtLeast(1)
          1 -> (config.mediumIntervalDays.coerceAtLeast(1) * 2).coerceAtLeast(4)
          else -> max(card.intervalDays + 1, (card.intervalDays * updatedEase).roundToInt())
        }
        card.copy(
          intervalDays = nextDays,
          easeFactor = updatedEase,
          repetitions = card.repetitions + 1,
          nextReviewAtMillis = nowMillis + nextDays * MILLIS_PER_DAY,
          lastReviewedAtMillis = nowMillis,
          totalReviews = card.totalReviews + 1,
        )
      }
      ReviewRating.EASY -> {
        val nextDays = when (card.repetitions) {
          0 -> config.easyIntervalDays.coerceAtLeast(2)
          1 -> (config.easyIntervalDays * 2 * config.easyBonusMultiplier).roundToInt().coerceAtLeast(6)
          else -> max(
            card.intervalDays + 2,
            (card.intervalDays * updatedEase * config.easyBonusMultiplier).roundToInt(),
          )
        }
        card.copy(
          intervalDays = nextDays,
          easeFactor = updatedEase,
          repetitions = card.repetitions + 1,
          nextReviewAtMillis = nowMillis + nextDays * MILLIS_PER_DAY,
          lastReviewedAtMillis = nowMillis,
          totalReviews = card.totalReviews + 1,
        )
      }
    }
  }

  /**
   * Manual review mode preserves the user's spaced repetition interval state while tracking review touch.
   */
  fun recordManualReview(
    card: FlashcardItem,
    nowMillis: Long = System.currentTimeMillis(),
  ): FlashcardItem =
    card.copy(
      lastReviewedAtMillis = nowMillis,
      totalReviews = card.totalReviews + 1,
    )

  fun previewIntervalLabel(
    card: FlashcardItem,
    rating: ReviewRating,
    config: SpacedRepetitionConfig = SpacedRepetitionConfig(),
  ): LocalizedText {
    val projected = computeNextReview(card, rating, config, nowMillis = 0L)
    return if (projected.intervalDays <= 0) {
      LocalizedText("${config.againDelayMinutes} دقیقه", "${config.againDelayMinutes}m")
    } else {
      LocalizedText("${projected.intervalDays} روز", "${projected.intervalDays}d")
    }
  }
}
