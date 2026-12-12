package red.line.studentsuite.feature.calculator.domain

import kotlin.math.sqrt
import red.line.studentsuite.core.common.model.LocalizedText

data class FrequencyItem(
  val value: Double,
  val count: Int,
  val percentage: Double,
)

data class HistogramBin(
  val label: String,
  val count: Int,
)

data class StatisticsSummary(
  val count: Int,
  val sum: Double,
  val mean: Double,
  val median: Double,
  val modes: List<Double>,
  val min: Double,
  val max: Double,
  val range: Double,
  val populationVariance: Double,
  val sampleVariance: Double?,
  val populationStdDev: Double,
  val sampleStdDev: Double?,
  val percentChangeFirstToLast: Double?,
  val frequencies: List<FrequencyItem>,
  val histogramBins: List<HistogramBin>,
)

sealed interface StatisticsResult {
  data class Success(val summary: StatisticsSummary) : StatisticsResult
  data class Error(val message: LocalizedText) : StatisticsResult
}

class StatisticsEngine(
  private val evaluator: ScientificExpressionEvaluator = ScientificExpressionEvaluator(),
) {
  fun parseNumbers(rawInput: String): Pair<List<Double>, LocalizedText?> {
    val normalized = normalizeInput(rawInput)
    if (normalized.isBlank()) {
      return emptyList<Double>() to LocalizedText(
        fa = "لطفاً حداقل یک عدد وارد کنید یا فهرست اعداد را جای‌گذاری کنید.",
        en = "Please enter or paste at least one number.",
      )
    }
    val tokens = normalized.split(Regex("[\\s,;،]+")).filter { it.isNotBlank() }
    if (tokens.isEmpty()) {
      return emptyList<Double>() to LocalizedText(
        fa = "هیچ داده عددی معتبری یافت نشد.",
        en = "No valid numeric data found.",
      )
    }
    val numbers = mutableListOf<Double>()
    for (token in tokens) {
      val parsed = token.toDoubleOrNull()
      if (parsed == null || parsed.isNaN() || parsed.isInfinite()) {
        return emptyList<Double>() to LocalizedText(
          fa = "مقدار نامعتبر یافت شد: «$token». فقط اعداد صحیح یا اعشاری با جداکننده فاصله یا کاما وارد کنید.",
          en = "Invalid value found: \"$token\". Use valid numbers separated by spaces or commas.",
        )
      }
      numbers.add(parsed)
    }
    return numbers to null
  }

  fun analyze(rawInput: String): StatisticsResult {
    val (numbers, error) = parseNumbers(rawInput)
    if (error != null) return StatisticsResult.Error(error)
    return analyzeNumbers(numbers)
  }

  fun analyzeNumbers(numbers: List<Double>): StatisticsResult {
    if (numbers.isEmpty()) {
      return StatisticsResult.Error(
        LocalizedText("مجموعه داده‌ها خالی است.", "Dataset is empty."),
      )
    }
    val sorted = numbers.sorted()
    val count = numbers.size
    val sum = numbers.sum()
    val mean = sum / count
    val median = if (count % 2 == 1) {
      sorted[count / 2]
    } else {
      (sorted[count / 2 - 1] + sorted[count / 2]) / 2.0
    }
    val min = sorted.first()
    val max = sorted.last()
    val range = max - min

    val freqMap = linkedMapOf<Double, Int>()
    for (v in sorted) {
      freqMap[v] = (freqMap[v] ?: 0) + 1
    }
    val maxFreq = freqMap.values.maxOrNull() ?: 1
    val modes = if (maxFreq > 1) {
      freqMap.filterValues { it == maxFreq }.keys.toList()
    } else {
      emptyList()
    }

    val squaredDiffSum = numbers.sumOf { (it - mean) * (it - mean) }
    val popVariance = squaredDiffSum / count
    val sampleVariance = if (count > 1) squaredDiffSum / (count - 1) else null
    val popStdDev = sqrt(popVariance)
    val sampleStdDev = sampleVariance?.let { sqrt(it) }

    val percentChange = if (count >= 2 && numbers.first() != 0.0) {
      ((numbers.last() - numbers.first()) / kotlin.math.abs(numbers.first())) * 100.0
    } else {
      null
    }

    val frequencies = freqMap.entries.map { (value, freq) ->
      FrequencyItem(
        value = value,
        count = freq,
        percentage = (freq * 100.0) / count,
      )
    }

    val bins = buildHistogram(sorted, frequencies)

    return StatisticsResult.Success(
      StatisticsSummary(
        count = count,
        sum = sum,
        mean = mean,
        median = median,
        modes = modes,
        min = min,
        max = max,
        range = range,
        populationVariance = popVariance,
        sampleVariance = sampleVariance,
        populationStdDev = popStdDev,
        sampleStdDev = sampleStdDev,
        percentChangeFirstToLast = percentChange,
        frequencies = frequencies,
        histogramBins = bins,
      ),
    )
  }

  private fun buildHistogram(
    sorted: List<Double>,
    frequencies: List<FrequencyItem>,
  ): List<HistogramBin> {
    if (frequencies.size <= 6) {
      return frequencies.map { item ->
        HistogramBin(
          label = formatCompact(item.value),
          count = item.count,
        )
      }
    }
    val min = sorted.first()
    val max = sorted.last()
    val binCount = 5
    val span = (max - min).coerceAtLeast(1e-9)
    val width = span / binCount
    val counts = IntArray(binCount)
    for (value in sorted) {
      val rawIndex = ((value - min) / width).toInt()
      val idx = rawIndex.coerceIn(0, binCount - 1)
      counts[idx]++
    }
    return (0 until binCount).map { idx ->
      val start = min + idx * width
      HistogramBin(
        label = formatCompact(start),
        count = counts[idx],
      )
    }
  }

  private fun formatCompact(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else String.format(java.util.Locale.US, "%.2f", value)

  private fun normalizeInput(rawInput: String): String {
    val sb = StringBuilder(rawInput.length)
    for (ch in rawInput) {
      when (ch) {
        in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
        in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
        '٫' -> sb.append('.')
        '−', '–' -> sb.append('-')
        else -> sb.append(ch)
      }
    }
    return evaluator.normalizeDigitsAndSymbols(sb.toString())
      .replace('*', ' ') // unused
      .let {
        // Keep separators intact cleanly without stripping commas
        val cleaned = StringBuilder(rawInput.length)
        for (ch in rawInput) {
          when (ch) {
            in '۰'..'۹' -> cleaned.append(('0'.code + (ch.code - '۰'.code)).toChar())
            in '٠'..'٩' -> cleaned.append(('0'.code + (ch.code - '٠'.code)).toChar())
            '٫' -> cleaned.append('.')
            '−', '–' -> cleaned.append('-')
            else -> cleaned.append(ch)
          }
        }
        cleaned.toString()
      }
  }
}
